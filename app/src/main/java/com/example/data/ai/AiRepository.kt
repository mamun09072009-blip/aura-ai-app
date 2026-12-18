package com.example.data.ai

import android.graphics.Bitmap
import com.example.data.firebase.ChatMessageRecord
import com.example.data.firebase.MemoryRecord
import com.example.domain.model.AiPersona
import com.example.domain.model.PreferredLanguage
import com.example.domain.model.StudioTool
import kotlinx.coroutines.flow.Flow

sealed interface AiStreamEvent {
    data class Delta(val accumulatedText: String) : AiStreamEvent
    data class Completed(val fullText: String) : AiStreamEvent
}

data class AiToolResult(
    val title: String,
    val content: String
)

data class AiGeneratedImageResult(
    val prompt: String,
    val aspectRatio: String,
    val bitmap: Bitmap
)

interface AiRepository {
    val isLiveGeminiConnected: Boolean

    fun streamChatReply(
        prompt: String,
        persona: AiPersona,
        history: List<ChatMessageRecord>,
        memories: List<MemoryRecord>,
        userName: String,
        language: PreferredLanguage,
        imageUri: String?
    ): Flow<AiStreamEvent>

    suspend fun analyzeImage(
        imageUri: String,
        question: String,
        language: PreferredLanguage
    ): AiToolResult

    suspend fun generateImage(
        prompt: String,
        aspectRatio: String
    ): AiGeneratedImageResult

    suspend fun runQuickTool(
        tool: StudioTool,
        input: String,
        language: PreferredLanguage
    ): AiToolResult
}
