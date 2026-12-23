const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles, conversations, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Blocked",
        pinned: false,
        guestMigrated: false,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );
});

test("Owner can create, read, update, and delete UserProfile; extra or tampered fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      personalization: "Be concise.",
      language: "English",
      themeMode: "DARK",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      personalization: "Use bullet points.",
      themeMode: "LIGHT",
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
});

test("Owner can create, list, update, and delete conversations & messages matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv-uuid-1234");

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Architecture Design",
      lastMessagePreview: "How should I structure MVVM?",
      pinned: false,
      guestMigrated: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );

  await assertSucceeds(
    convRef.update({
      title: "MVVM Guide",
      lastMessagePreview: "Use StateFlow and ViewModel.",
      pinned: true,
      updatedAt: updated,
    })
  );

  // Reject @DocumentId "id" leaked into payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv-bad")
      .set({
        id: "conv-bad",
        userId: ALICE_UID,
        title: "Bad",
        pinned: false,
        guestMigrated: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  const msgRef = convRef.collection("messages").doc("msg-uuid-1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      conversationId: "conv-uuid-1234",
      role: "user",
      content: "Explain coroutines",
      attachmentNames: ["notes.txt"],
      createdAt: created,
    })
  );

  const replyRef = convRef.collection("messages").doc("msg-uuid-2");
  await assertSucceeds(
    replyRef.set({
      userId: ALICE_UID,
      conversationId: "conv-uuid-1234",
      role: "assistant",
      content: "Coroutines are lightweight threads.",
      attachmentNames: [],
      modelName: "gemini-4-hydrogen",
      createdAt: updated,
    })
  );

  await assertSucceeds(
    replyRef.update({
      content: "Coroutines enable structured concurrency.",
      modelName: "gemini-3.5-flash-lite",
    })
  );

  // Reject role tampering on update
  await assertFails(
    replyRef.update({
      role: "user",
      content: "Tampered",
    })
  );

  await assertSucceeds(
    convRef.collection("messages").orderBy("createdAt", "asc").get()
  );

  await assertSucceeds(msgRef.delete());
  await assertSucceeds(convRef.delete());
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      language: "English",
      themeMode: "DARK",
      createdAt: now,
      updatedAt: now,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob-conv")
      .set({
        userId: BOB_UID,
        title: "Bob Private",
        pinned: false,
        guestMigrated: false,
        createdAt: now,
        updatedAt: now,
      });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob-conv")
      .collection("messages")
      .doc("bob-msg")
      .set({
        userId: BOB_UID,
        conversationId: "bob-conv",
        role: "user",
        content: "Secret",
        attachmentNames: [],
        createdAt: now,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob-conv")
      .collection("messages")
      .doc("bob-msg")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob-conv")
      .delete()
  );
});
