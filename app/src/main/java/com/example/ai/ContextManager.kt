package com.example.ai

import com.example.data.model.AppSettings
import com.example.data.model.ChatMessage
import com.example.data.model.GfProfile
import com.example.data.model.MessageRole
import com.example.data.model.PromptTool

/**
 * Smart Context Manager responsible for building strictly isolated, token-budgeted
 * request contexts for both Normal Chat and GF Mode:
 *
 * 1. Identify active mode (NORMAL vs GF).
 * 2. Load the appropriate system instructions (NormalChatEngine or GFChatEngine).
 * 3. Retrieve and trim the current conversation window (preserving clean alternation).
 * 4. Retrieve mode-isolated permitted long-term memory + conversation summary.
 * 5. Ingest and validate attachments (images, PDFs, text/code files).
 * 6. Return a PreparedAiContext ready for StreamingResponseManager.
 */
class ContextManager(
    private val aiEngine: AIEngine,
    private val normalChatEngine: NormalChatEngine,
    private val gfChatEngine: GFChatEngine,
    private val memoryManager: MemoryManager,
    private val imageUnderstandingManager: ImageUnderstandingManager
) {
    suspend fun prepareContext(
        input: EngineContextInput,
        settings: AppSettings,
        activeTool: PromptTool?,
        memoryEnabled: Boolean,
        gfProfile: GfProfile? = null,
        gfAdultConfirmed: Boolean = false
    ): PreparedAiContext {
        val config = aiEngine.config

        // 1 & 2. Identify active mode and load strictly separated system instructions
        val systemInstruction = when (input.mode) {
            AiMode.NORMAL -> normalChatEngine.buildSystemInstruction(
                settings = settings,
                activeTool = activeTool,
                isContinuation = input.isContinuation
            )
            AiMode.GF -> {
                requireNotNull(gfProfile) { "GF Profile must be configured before starting GF Mode chat." }
                gfChatEngine.buildSystemInstruction(
                    gfProfile = gfProfile,
                    activeTool = activeTool,
                    adultConfirmed = gfAdultConfirmed,
                    isContinuation = input.isContinuation
                )
            }
        }

        // 3. Filter clean messages & apply sliding context window budget
        val cleanHistory = input.historyMessages.filter {
            !it.isStreaming && !it.isError && it.content.isNotBlank() && it.conversationId == input.conversationId
        }
        val windowedTurns = buildBudgetedTurns(
            messages = cleanHistory,
            maxMessages = config.maxRecentMessages,
            maxChars = config.maxHistoryChars
        )

        // 4. Retrieve mode-isolated summary & approved long-term memory ONLY for input.mode + input.ownerId
        val summary = if (memoryEnabled && input.conversationId.isNotBlank() && cleanHistory.size >= 4) {
            memoryManager.getConversationSummary(
                conversationId = input.conversationId,
                mode = input.mode,
                ownerId = input.ownerId
            )?.summaryText
        } else {
            null
        }

        val memoryBlock = memoryManager.buildMemoryContextBlock(
            mode = input.mode,
            ownerId = input.ownerId,
            enabled = memoryEnabled,
            maxEntries = config.maxMemoryEntriesInContext,
            maxChars = config.maxMemoryCharsInContext
        )

        // 5. Process multimodal attachments (images, PDFs, text/code docs)
        val mediaPayload = imageUnderstandingManager.prepareMediaPayload(input.attachments)

        return PreparedAiContext(
            mode = input.mode,
            ownerId = input.ownerId,
            conversationId = input.conversationId,
            systemInstruction = systemInstruction,
            summaryContext = summary,
            memoryContext = memoryBlock,
            historyTurns = windowedTurns,
            userPrompt = input.userPrompt,
            attachments = input.attachments,
            mediaPayload = mediaPayload,
            modelName = config.primaryModelName,
            maxOutputTokens = config.maxOutputTokens,
            isContinuation = input.isContinuation
        )
    }

    private fun buildBudgetedTurns(
        messages: List<ChatMessage>,
        maxMessages: Int,
        maxChars: Int
    ): List<AiConversationTurn> {
        val recent = messages.takeLast(maxMessages)
        val selectedReversed = mutableListOf<AiConversationTurn>()
        var charTotal = 0

        for (msg in recent.asReversed()) {
            val len = msg.content.length
            if (selectedReversed.isNotEmpty() && charTotal + len > maxChars) break
            val clipped = if (len > maxChars) msg.content.takeLast(maxChars) else msg.content
            selectedReversed.add(
                AiConversationTurn(
                    isUser = msg.role == MessageRole.USER,
                    text = clipped
                )
            )
            charTotal += clipped.length
        }

        // Ensure history starts with a user turn when possible for clean Gemini alternation
        val ordered = selectedReversed.asReversed().toMutableList()
        while (ordered.isNotEmpty() && !ordered.first().isUser) {
            ordered.removeAt(0)
        }
        return ordered
    }
}
