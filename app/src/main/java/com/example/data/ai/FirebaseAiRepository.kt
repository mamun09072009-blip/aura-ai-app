package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.firebase.ChatMessageRecord
import com.example.data.firebase.MemoryRecord
import com.example.domain.model.AiPersona
import com.example.domain.model.PreferredLanguage
import com.example.domain.model.StudioTool
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class FirebaseAiRepository(
    private val appContext: Context
) : AiRepository {
    override val isLiveGeminiConnected: Boolean = true

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstructionText) }
    )

    private fun buildSystemInstruction(
        persona: AiPersona,
        memories: List<MemoryRecord>,
        userName: String,
        language: PreferredLanguage
    ): String {
        val langRule = when (language) {
            PreferredLanguage.BENGALI -> "Always respond primarily in natural, clear Bengali (বাংলা), keeping code or technical identifiers in English."
            PreferredLanguage.ENGLISH -> "Always respond in clear, natural English."
            PreferredLanguage.BILINGUAL -> "Match the user's language automatically (natural Bengali when the user writes in Bengali, English when the user writes in English)."
        }
        val memorySection = if (memories.isEmpty()) {
            "No custom user memories saved yet."
        } else {
            memories.take(15).joinToString("\n") { "- [${it.category}] ${it.fact}" }
        }
        return """
            You are Aura AI, an intelligent, warm, modern personal AI assistant for $userName.
            Active Persona: ${persona.title} — ${persona.subtitle}.
            Language Rule: $langRule
            User Personal Memory Vault:
            $memorySection

            Guidelines:
            - Be accurate, practical, well-structured (use concise headings, bullet points, and fenced code blocks when helpful).
            - Tailor examples and tone using the user's Personal Memory Vault naturally without sounding robotic.
        """.trimIndent()
    }

    private val primaryStudioModel by lazy {
        createTextModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            systemInstructionText = "You are Aura Studio, an expert multimodal AI assistant skilled at vision analysis, software engineering, writing, translation, and study planning. Format outputs cleanly in markdown."
        )
    }

    private val fallbackStudioModel by lazy {
        createTextModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemInstructionText = "You are Aura Studio, an expert multimodal AI assistant skilled at vision analysis, software engineering, writing, translation, and study planning. Format outputs cleanly in markdown."
        )
    }

    private fun createImageModel(aspectRatio: String): GenerativeModel {
        val mappedRatio = when (aspectRatio) {
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.SQUARE_1x1
        }
        return Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(mappedRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun streamChatReply(
        prompt: String,
        persona: AiPersona,
        history: List<ChatMessageRecord>,
        memories: List<MemoryRecord>,
        userName: String,
        language: PreferredLanguage,
        imageUri: String?
    ): Flow<AiStreamEvent> = flow {
        val systemInstruction = buildSystemInstruction(persona, memories, userName, language)
        val primary = createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallback = createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)

        val chatHistory: List<Content> = history
            .filter { it.content.isNotBlank() }
            .takeLast(16)
            .map { msg ->
                val role = if (msg.role == "assistant") "model" else "user"
                content(role) { text(msg.content) }
            }

        val attachedBitmap = imageUri?.let { loadScaledBitmap(it) }
        val outgoingContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(prompt)
        }

        val fullText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(AiStreamEvent.Delta(accumulated.toString()))
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        emit(AiStreamEvent.Completed(fullText))
    }

    override suspend fun analyzeImage(
        imageUri: String,
        question: String,
        language: PreferredLanguage
    ): AiToolResult {
        val bitmap = loadScaledBitmap(imageUri)
            ?: throw IllegalArgumentException("Could not read the selected image.")
        val langHint = when (language) {
            PreferredLanguage.BENGALI -> "Respond in natural Bengali."
            PreferredLanguage.ENGLISH -> "Respond in English."
            PreferredLanguage.BILINGUAL -> "Respond in the language of the question (Bengali if asked in Bengali, otherwise English)."
        }
        val query = question.trim().ifBlank {
            "Describe this image in detail, extract any visible text, and highlight key insights."
        }
        val promptContent = content {
            image(bitmap)
            text("$query\n\n$langHint")
        }

        val fullText = runWithFallback(primaryStudioModel, fallbackStudioModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                chunk.text?.let { if (it.isNotEmpty()) buffer.append(it) }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Model returned an empty vision analysis.")
        }
        return AiToolResult(title = "Vision Analysis", content = fullText)
    }

    override suspend fun generateImage(
        prompt: String,
        aspectRatio: String
    ): AiGeneratedImageResult {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Please enter an image prompt." }
        val model = createImageModel(aspectRatio)
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            model.generateContent(cleanPrompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
            ?: throw IllegalStateException("No image was returned by Gemini.")

        return AiGeneratedImageResult(
            prompt = cleanPrompt,
            aspectRatio = aspectRatio,
            bitmap = imagePart.image
        )
    }

    override suspend fun runQuickTool(
        tool: StudioTool,
        input: String,
        language: PreferredLanguage
    ): AiToolResult {
        val cleanInput = input.trim().ifBlank { tool.defaultPrompt }
        val langHint = when (language) {
            PreferredLanguage.BENGALI -> "Respond in natural Bengali (keep code in English)."
            PreferredLanguage.ENGLISH -> "Respond in clear English."
            PreferredLanguage.BILINGUAL -> "Match the input language naturally."
        }
        val taskPrompt = when (tool) {
            StudioTool.CODE_ARCHITECT -> "Act as a senior software architect. Solve or explain clearly with clean production code and concise notes:\n$cleanInput"
            StudioTool.SMART_WRITER -> "Act as a creative writer & editor. Craft polished, engaging copy for:\n$cleanInput"
            StudioTool.BILINGUAL_TRANSLATOR -> "Translate naturally between Bengali and English, preserving tone and nuance:\n$cleanInput"
            StudioTool.STUDY_FLASHCARDS -> "Create 4 concise Q&A study flashcards with clear answers for:\n$cleanInput"
            StudioTool.DAY_PLANNER -> "Build a practical time-blocked focus schedule with short breaks for:\n$cleanInput"
        }
        val fullPrompt = "$taskPrompt\n\n$langHint"

        val fullText = runWithFallback(primaryStudioModel, fallbackStudioModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                chunk.text?.let { if (it.isNotEmpty()) buffer.append(it) }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
        return AiToolResult(title = tool.title, content = fullText)
    }

    private suspend fun loadScaledBitmap(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1280) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image URI", e)
            null
        }
    }
}
