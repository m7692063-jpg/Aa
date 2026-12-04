package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiWorldDatabase
import com.example.data.ChatMessageEntity
import com.example.data.ChatRepository
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var database: AiWorldDatabase
    private lateinit var repository: ChatRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AiWorldDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ChatRepository(database.chatDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AI World", appName)
    }

    @Test
    fun `seed welcome message and export valid json history`() = runTest {
        repository.ensureWelcomeMessage()
        repository.saveUserMessage("Tum kaun ho?")
        repository.saveAssistantMessage("Main AI World hoon, Shahid ke project ka assistant.")

        val snapshot = repository.getSnapshot()
        assertEquals(3, snapshot.size)

        val jsonText = repository.buildExportJson(snapshot)
        val parsed = JSONObject(jsonText)
        assertEquals("AI World", parsed.getString("app"))
        assertEquals("Shahid", parsed.getString("creator"))
        assertEquals(3, parsed.getInt("messageCount"))

        val messagesArray = parsed.getJSONArray("messages")
        assertEquals(ChatMessageEntity.ROLE_USER, messagesArray.getJSONObject(1).getString("role"))
        assertTrue(messagesArray.getJSONObject(1).getString("text").contains("Tum kaun ho?"))
    }
}
