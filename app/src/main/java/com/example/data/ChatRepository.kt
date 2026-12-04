package com.example.data

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ChatRepository(private val chatDao: ChatDao) {

    val messages: Flow<List<ChatMessageEntity>> = chatDao.observeMessages()

    suspend fun ensureWelcomeMessage() {
        if (chatDao.getMessageCount() == 0) {
            chatDao.insertMessage(
                ChatMessageEntity(
                    role = ChatMessageEntity.ROLE_ASSISTANT,
                    text = INITIAL_WELCOME_MESSAGE
                )
            )
        }
    }

    suspend fun getSnapshot(): List<ChatMessageEntity> = chatDao.getMessagesSnapshot()

    suspend fun saveUserMessage(text: String) {
        chatDao.insertMessage(
            ChatMessageEntity(
                role = ChatMessageEntity.ROLE_USER,
                text = text
            )
        )
    }

    suspend fun saveAssistantMessage(text: String) {
        chatDao.insertMessage(
            ChatMessageEntity(
                role = ChatMessageEntity.ROLE_ASSISTANT,
                text = text
            )
        )
    }

    suspend fun clearAndReset() {
        chatDao.clearAll()
        chatDao.insertMessage(
            ChatMessageEntity(
                role = ChatMessageEntity.ROLE_ASSISTANT,
                text = CLEARED_WELCOME_MESSAGE
            )
        )
    }

    fun buildExportJson(messages: List<ChatMessageEntity>): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val itemsArray = JSONArray()
        messages.forEach { msg ->
            itemsArray.put(
                JSONObject().apply {
                    put("role", msg.role)
                    put("text", msg.text)
                    put("timestampMillis", msg.timestampMillis)
                    put("timestampIso", isoFormatter.format(Date(msg.timestampMillis)))
                }
            )
        }

        val root = JSONObject().apply {
            put("app", "AI World")
            put("creator", "Shahid")
            put("exportedAt", isoFormatter.format(Date()))
            put("messageCount", messages.size)
            put("messages", itemsArray)
        }

        return root.toString(2)
    }

    fun buildShareTranscript(messages: List<ChatMessageEntity>): String {
        val timeFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        return buildString {
            appendLine("AI World — Chat History")
            appendLine("Project Creator: Shahid")
            appendLine("Messages: ${messages.size}")
            appendLine("--------------------------------")
            messages.forEach { msg ->
                val sender = if (msg.role == ChatMessageEntity.ROLE_USER) "Aap" else "AI World"
                val time = timeFormatter.format(Date(msg.timestampMillis))
                appendLine("[$time] $sender:")
                appendLine(msg.text)
                appendLine()
            }
        }.trim()
    }

    companion object {
        const val INITIAL_WELCOME_MESSAGE =
            "Main AI World hoon. Mujhe maloom hai ke Shahid is project ke creator hain. Aap mujhse Urdu, Roman Urdu ya English mein baat kar sakte hain."

        const val CLEARED_WELCOME_MESSAGE =
            "Chat clear ho gayi. Main AI World hoon, Shahid ke project ka assistant. Naya sawal poochhein!"
    }
}
