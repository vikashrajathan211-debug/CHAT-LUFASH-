package com.example.voice

enum class DetectedSpeechLanguage(
    val languageCode: String,
    val displayName: String
) {
    HINDI("hi-IN", "Hindi (India)"),
    HINGLISH("hi-IN", "Hinglish (India)"),
    ENGLISH("en-IN", "English (India)")
}

enum class VoiceEmotion(
    val displayLabel: String,
    val deliveryInstruction: String
) {
    HAPPY_EXCITED(
        "Happy & excited",
        "Speak with genuine warmth, gentle enthusiasm, and a bright natural smile—never overly theatrical or shrill."
    ),
    EMPATHETIC_SAD(
        "Empathetic & soft",
        "Speak softly with sincere empathy, unhurried pacing, and gentle care."
    ),
    WARM_CARING(
        "Warm & caring",
        "Speak in a warm, friendly, affectionate conversational Indian female voice with realistic pauses and calm intimacy."
    ),
    SERIOUS_PROFESSIONAL(
        "Serious & clear",
        "Speak clearly, steadily, and thoughtfully with composed professionalism and crisp articulation."
    ),
    CURIOUS_SURPRISED(
        "Curious & expressive",
        "Speak with natural curiosity, light upward inflection, and conversational surprise—not exaggerated."
    ),
    CALM_REASSURING(
        "Calm & reassuring",
        "Speak slowly, smoothly, and reassuringly with gentle warmth and steady breathing pauses."
    ),
    ROMANTIC_PLAYFUL(
        "Romantic & playful",
        "Speak softly, warmly, and playfully with subtle charm and natural poise—never artificial or overly sweet."
    )
}

data class NormalizedSpeechPayload(
    val normalizedText: String,
    val chunks: List<String>,
    val detectedLanguage: DetectedSpeechLanguage,
    val emotion: VoiceEmotion
)

/**
 * Normalizes AI response text for natural Indian female TTS delivery across
 * Devanagari Hindi, Roman Hindi / Hinglish, and Indian English without altering meaning.
 */
object SpeechTextNormalizer {

    const val CONSISTENT_VOICE_NAME = "Kore"
    const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"

    private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
    private val LATIN_WORD_REGEX = Regex("\\b[a-zA-Z]{2,}\\b")
    private val DATE_DMY_REGEX = Regex("\\b(\\d{1,2})/(\\d{1,2})/(\\d{4})\\b")
    private val DATE_ISO_REGEX = Regex("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b")

    private val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val ROMAN_HINDI_MARKERS = setOf(
        "namaste", "kaise", "kaisi", "kaisa", "aap", "main", "mein", "hoon", "hu", "hain", "hai",
        "arey", "arre", "wah", "waah", "chaliye", "chalo", "ab", "ise", "shuru", "karte", "karo",
        "kya", "nahi", "nahin", "haan", "han", "bahut", "bohot", "accha", "achha", "acha", "theek",
        "thik", "yaar", "bhai", "dost", "jaan", "pyaar", "pyar", "dil", "tum", "tera", "meri",
        "mera", "mere", "tumhara", "tumhari", "samajh", "madad", "batao", "bata", "sun", "suno",
        "baat", "din", "raat", "khush", "dukhi", "pareshan", "fikr", "chinta", "zaroor", "bilkul",
        "kyunki", "lekin", "magar", "phir", "fir", "abhi", "aaj", "kal", "karna", "hoga", "hogi",
        "lagta", "lagti", "chahta", "chahti", "sakhte", "sakte", "sakta", "sakti", "yahan", "wahan",
        "bhi", "aur", "par", "se", "ko", "ka", "ki", "ke", "ne"
    )

    private val EXCITED_MARKERS = listOf(
        "वाह", "शानदार", "बधाई", "कमाल", "amazing", "awesome", "great!", "congratulations",
        "wonderful", "excited", "yay", "fantastic", "brilliant", "arey wah", "arre wah", "waah"
    )

    private val SAD_EMPATHETIC_MARKERS = listOf(
        "sorry", "दुख", "माफ़", "माफ", "दर्द", "तनाव", "अकेला", "परेशान", "चिंता मत",
        "i understand how hard", "that sounds tough", "heartbreak", "miss you", "sad", "hurt",
        "lonely", "stressed", "grief", "painful", "difficult time"
    )

    private val ROMANTIC_PLAYFUL_MARKERS = listOf(
        "jaan", "baby", "sweetheart", "darling", "flirt", "tease", "romantic", "intimate",
        "प्यार", "दिल", "मोहब्बत", "जान", "इश्क", "kiss", "cuddle", "miss you", "crush",
        "cute", "charming", "date night", "attraction", "desire"
    )

    private val CURIOUS_MARKERS = listOf(
        "really?", "wait,", "interesting", "wonder", "curious", "what do you think",
        "क्या सच में", "दिलचस्प", "सोचिए", "imagine", "did you know"
    )

    private val CALM_REASSURING_MARKERS = listOf(
        "breathe", "calm", "relax", "take your time", "don't worry", "it's okay", "it is okay",
        "शांत", "चिंता मत", "घबराओ मत", "आराम से", "सब ठीक", "sab theek", "tension mat", "slowly"
    )

    private val SERIOUS_PROFESSIONAL_MARKERS = listOf(
        "architecture", "algorithm", "exception", "compiler", "gradle", "security", "database",
        "contract", "legal", "medical", "symptom", "diagnosis", "financial", "policy",
        "steps:", "summary:", "warning:", "important:"
    )

    fun prepareForSpeech(
        rawText: String,
        preferredLanguageSetting: String = "English",
        maxChunkChars: Int = 420
    ): NormalizedSpeechPayload {
        val cleaned = normalizeText(rawText)
        val language = detectLanguage(cleaned, preferredLanguageSetting)
        val emotion = detectEmotion(rawText)
        val chunks = splitIntoNaturalChunks(cleaned, maxChunkChars)
        return NormalizedSpeechPayload(
            normalizedText = cleaned,
            chunks = chunks,
            detectedLanguage = language,
            emotion = emotion
        )
    }

    fun normalizeText(raw: String): String {
        var text = raw
            .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("!\\[[^]]*]\\([^)]+\\)"), " ")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*[-*•]+\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("\\*\\*|__|~~"), "")
            .replace(Regex("[*_>]"), " ")

        // Normalize dates before punctuation cleanup (preserve meaning)
        text = DATE_ISO_REGEX.replace(text) { m ->
            val year = m.groupValues[1]
            val monthIdx = (m.groupValues[2].toIntOrNull() ?: 0) - 1
            val day = m.groupValues[3].toIntOrNull() ?: 0
            val monthName = MONTH_NAMES.getOrNull(monthIdx)
            if (monthName != null && day in 1..31) "$day $monthName $year" else m.value
        }
        text = DATE_DMY_REGEX.replace(text) { m ->
            val day = m.groupValues[1].toIntOrNull() ?: 0
            val monthIdx = (m.groupValues[2].toIntOrNull() ?: 0) - 1
            val year = m.groupValues[3]
            val monthName = MONTH_NAMES.getOrNull(monthIdx)
            if (monthName != null && day in 1..31) "$day $monthName $year" else m.value
        }

        // Normalize common symbols & abbreviations for smoother speech
        text = text
            .replace("₹", " rupees ")
            .replace("%", " percent")
            .replace("&", " and ")
            .replace(Regex("\\bDr\\."), "Doctor")
            .replace(Regex("\\bMr\\."), "Mister")
            .replace(Regex("\\bMrs\\."), "Missus")
            .replace(Regex("\\bMs\\."), "Miss")
            .replace(Regex("\\bvs\\.", RegexOption.IGNORE_CASE), "versus")
            .replace(Regex("\\be\\.g\\.", RegexOption.IGNORE_CASE), "for example")
            .replace(Regex("\\bi\\.e\\.", RegexOption.IGNORE_CASE), "that is")
            .replace(Regex("\\betc\\.", RegexOption.IGNORE_CASE), "et cetera")
            .replace(Regex("\\bAPI\\b"), "A P I")
            .replace(Regex("\\bAPK\\b"), "A P K")
            .replace(Regex("\\bSDK\\b"), "S D K")
            .replace(Regex("\\bURL\\b"), "U R L")
            .replace(Regex("[❤️💕💖💗💓💞🥰😊😍😉😘😌😔😢😭🤗🔥✨🌟🎉👏🙏]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        return text
    }

    fun detectLanguage(text: String, preferredLanguageSetting: String = "English"): DetectedSpeechLanguage {
        val hasDevanagari = DEVANAGARI_REGEX.containsMatchIn(text)
        val latinWords = LATIN_WORD_REGEX.findAll(text).map { it.value.lowercase() }.toList()
        val hindiRomanHits = latinWords.count { it in ROMAN_HINDI_MARKERS }
        val nonHindiLatinCount = latinWords.count { it !in ROMAN_HINDI_MARKERS }

        return when {
            hasDevanagari && nonHindiLatinCount >= 1 -> DetectedSpeechLanguage.HINGLISH
            hasDevanagari -> DetectedSpeechLanguage.HINDI
            hindiRomanHits >= 2 && nonHindiLatinCount >= 1 -> DetectedSpeechLanguage.HINGLISH
            hindiRomanHits >= 2 -> DetectedSpeechLanguage.HINDI
            preferredLanguageSetting.equals("Hindi", ignoreCase = true) -> DetectedSpeechLanguage.HINDI
            preferredLanguageSetting.equals("Hinglish", ignoreCase = true) -> DetectedSpeechLanguage.HINGLISH
            else -> DetectedSpeechLanguage.ENGLISH
        }
    }

    fun detectEmotion(rawText: String): VoiceEmotion {
        val lower = rawText.lowercase()
        val hasExclamation = rawText.contains('!')
        val hasQuestion = rawText.contains('?')

        return when {
            SAD_EMPATHETIC_MARKERS.any { it in lower } -> VoiceEmotion.EMPATHETIC_SAD
            ROMANTIC_PLAYFUL_MARKERS.any { it in lower } -> VoiceEmotion.ROMANTIC_PLAYFUL
            CALM_REASSURING_MARKERS.any { it in lower } -> VoiceEmotion.CALM_REASSURING
            EXCITED_MARKERS.any { it in lower } -> VoiceEmotion.HAPPY_EXCITED
            SERIOUS_PROFESSIONAL_MARKERS.any { it in lower } -> VoiceEmotion.SERIOUS_PROFESSIONAL
            CURIOUS_MARKERS.any { it in lower } || (hasQuestion && hasExclamation) -> VoiceEmotion.CURIOUS_SURPRISED
            hasExclamation -> VoiceEmotion.HAPPY_EXCITED
            else -> VoiceEmotion.WARM_CARING
        }
    }

    fun splitIntoNaturalChunks(text: String, maxChars: Int = 420): List<String> {
        if (text.isBlank()) return emptyList()
        val sentences = text.split(Regex("(?<=[.!?।\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (sentences.isEmpty()) return listOf(text.take(maxChars))

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            if (sentence.length > maxChars) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
                // Split extra-long sentences at commas or spaces so long replies never cut off
                var start = 0
                while (start < sentence.length) {
                    val end = (start + maxChars).coerceAtMost(sentence.length)
                    val slice = if (end < sentence.length) {
                        val lastBreak = sentence.lastIndexOfAny(charArrayOf(',', ';', ' '), end)
                        if (lastBreak > start + maxChars / 2) lastBreak else end
                    } else {
                        end
                    }
                    chunks.add(sentence.substring(start, slice).trim())
                    start = slice.coerceAtLeast(start + 1)
                }
            } else if (current.isNotEmpty() && current.length + 1 + sentence.length > maxChars) {
                chunks.add(current.toString().trim())
                current.clear()
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }

        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks.filter { it.isNotBlank() }
    }

    fun buildTtsPrompt(
        chunkText: String,
        language: DetectedSpeechLanguage,
        emotion: VoiceEmotion,
        speechRate: Float
    ): String {
        val paceHint = when {
            speechRate < 0.88f -> "Use a relaxed, slightly slower pace."
            speechRate > 1.22f -> "Use a crisp, slightly brisk conversational pace while staying clear."
            else -> "Use a natural conversational pace with realistic pauses."
        }
        val langHint = when (language) {
            DetectedSpeechLanguage.HINDI ->
                "Read Devanagari Hindi naturally with an authentic Indian female voice, clear pronunciation, and smooth rhythm."
            DetectedSpeechLanguage.HINGLISH ->
                "Read this mixed Hindi-English (Hinglish) text naturally with one consistent Indian female voice. Pronounce English words cleanly inside Hindi sentences without abruptly switching accent."
            DetectedSpeechLanguage.ENGLISH ->
                "Read this in a warm, natural Indian English female voice with clear diction and realistic cadence."
        }

        return buildString {
            appendLine("Voice persona: CHAT LUFASH permanent Indian female voice—warm, natural, expressive, friendly, clear, and human-like. Never robotic, monotone, or overly theatrical.")
            appendLine("Language & pronunciation: $langHint")
            appendLine("Emotion & delivery: ${emotion.deliveryInstruction} $paceHint")
            appendLine("Strict rule: Read the transcript verbatim. Do not translate, summarize, add commentary, or change its meaning.")
            appendLine()
            append("Transcript: ")
            append(chunkText)
        }
    }

    val TEST_SENTENCES: Map<String, String> = mapOf(
        "Hindi" to "नमस्ते! आज आप कैसे हैं? मैं आपकी मदद करने के लिए यहाँ हूँ।",
        "Hinglish" to "अरे वाह! That's really amazing. चलिए, अब इसे शुरू करते हैं।",
        "English" to "Hello! I'm CHAT LUFASH. It's really nice talking to you."
    )
}
