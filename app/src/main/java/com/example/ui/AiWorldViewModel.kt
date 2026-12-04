package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ChatMessageEntity
import com.example.data.ChatRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "AiWorldViewModel"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_CONTEXT_MESSAGES = 80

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
    "deadline exceeded",
)

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data object Loading : AiGenerationState
    data class Streaming(val partialText: String) : AiGenerationState
    data class Error(val message: String, val failedPrompt: String) : AiGenerationState
}

class AiWorldViewModel(
    private val repository: ChatRepository
) : ViewModel() {

    private val aiWorldSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are AI World, the intelligent assistant for Shahid's AI World project ("Innovate • Chat • Explore • Grow").
                Core identity & behavior:
                - Name: AI World
                - Project Creator: Shahid
                - Purpose: Help users with questions across science, technology, education (taleem), coding, and writing.
                - Language: Respond in the user's language. When the user greets or writes in Roman Urdu (e.g., "Tum kaun ho?", "Assalamu alaikum"), reply in warm, clear Roman Urdu. If the user writes in English or Urdu script, reply in that language.
                - Memory: Conversation history is stored locally on the user's device and passed to you in chat history. If asked whether you remember earlier messages, accurately refer to the conversation turns present in your history (or note how many turns are visible) without inventing anything.
                - Honesty: Never fabricate real-time live news or browse claims if you do not have live web data; clearly state limitations when asked for breaking live news.
                - Style: Helpful, accurate, concise, and respectful.
                """.trimIndent()
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = aiWorldSystemInstruction
        )

    private val primaryModel by lazy {
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _generationState = MutableStateFlow<AiGenerationState>(AiGenerationState.Idle)
    val generationState: StateFlow<AiGenerationState> = _generationState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureWelcomeMessage()
        }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank()) return
        if (_generationState.value is AiGenerationState.Loading ||
            _generationState.value is AiGenerationState.Streaming
        ) {
            return
        }

        viewModelScope.launch {
            val priorHistory = repository.getSnapshot()
            repository.saveUserMessage(prompt)
            executeInference(prompt = prompt, priorMessages = priorHistory)
        }
    }

    fun retryFailedMessage() {
        val errorState = _generationState.value as? AiGenerationState.Error ?: return
        val prompt = errorState.failedPrompt
        viewModelScope.launch {
            val allMessages = repository.getSnapshot()
            val lastUserIndex = allMessages.indexOfLast {
                it.role == ChatMessageEntity.ROLE_USER && it.text == prompt
            }
            val priorHistory = if (lastUserIndex > 0) {
                allMessages.subList(0, lastUserIndex)
            } else {
                emptyList()
            }
            executeInference(prompt = prompt, priorMessages = priorHistory)
        }
    }

    fun dismissError() {
        if (_generationState.value is AiGenerationState.Error) {
            _generationState.value = AiGenerationState.Idle
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearAndReset()
            _generationState.value = AiGenerationState.Idle
        }
    }

    fun buildExportJson(): String = repository.buildExportJson(messages.value)

    fun buildShareTranscript(): String = repository.buildShareTranscript(messages.value)

    private suspend fun executeInference(
        prompt: String,
        priorMessages: List<ChatMessageEntity>
    ) {
        _generationState.value = AiGenerationState.Loading
        val chatHistory = buildGeminiHistory(priorMessages)

        try {
            val replyText = runWithFallback { model ->
                _generationState.value = AiGenerationState.Loading
                val chat = model.startChat(history = chatHistory)
                val accumulatedText = StringBuilder()
                chat.sendMessageStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulatedText.append(delta)
                        _generationState.value =
                            AiGenerationState.Streaming(accumulatedText.toString())
                    }
                }
                accumulatedText.toString()
            }

            if (replyText.isNotBlank()) {
                repository.saveAssistantMessage(replyText.trim())
                _generationState.value = AiGenerationState.Idle
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Received chat reply (${replyText.length} chars)")
                }
            } else {
                _generationState.value = AiGenerationState.Error(
                    message = "AI World ne khali jawab bheja. Dobara koshish karein.",
                    failedPrompt = prompt
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming chat timed out after fallback attempt", e)
            _generationState.value = AiGenerationState.Error(
                message = "Request timed out. Network check karke dobara koshish karein.",
                failedPrompt = prompt
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI chat failed", e)
            _generationState.value = AiGenerationState.Error(
                message = e.localizedMessage ?: "AI response generate nahi ho saka.",
                failedPrompt = prompt
            )
        }
    }

    private fun buildGeminiHistory(priorMessages: List<ChatMessageEntity>): List<Content> {
        val recent = priorMessages.takeLast(MAX_CONTEXT_MESSAGES)
        val mergedTurns = mutableListOf<Pair<String, StringBuilder>>()
        for (msg in recent) {
            val role = if (msg.role == ChatMessageEntity.ROLE_USER) "user" else "model"
            if (mergedTurns.isEmpty() && role == "model") {
                continue
            }
            val last = mergedTurns.lastOrNull()
            if (last != null && last.first == role) {
                last.second.append("\n").append(msg.text)
            } else {
                mergedTurns.add(role to StringBuilder(msg.text))
            }
        }
        return mergedTurns.map { (role, sb) ->
            content(role) { text(sb.toString()) }
        }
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}

class AiWorldViewModelFactory(
    private val repository: ChatRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AiWorldViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AiWorldViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
