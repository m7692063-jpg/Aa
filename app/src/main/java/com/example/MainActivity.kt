package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AiWorldDatabase
import com.example.data.ChatRepository
import com.example.ui.AiWorldViewModel
import com.example.ui.AiWorldViewModelFactory
import com.example.ui.components.AiWorldTopBar
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.IdentityHistoryScreen
import com.example.ui.theme.AIWorldTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AiWorldTab {
    CHAT,
    IDENTITY
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val database = AiWorldDatabase.getInstance(applicationContext)
        val repository = ChatRepository(database.chatDao())

        setContent {
            AIWorldTheme {
                val viewModel: AiWorldViewModel = viewModel(
                    factory = AiWorldViewModelFactory(repository)
                )
                AiWorldApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun AiWorldApp(viewModel: AiWorldViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AiWorldTab.CHAT) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    val exportSuccessMsg = stringResource(R.string.export_success_msg)
    val exportErrorMsg = stringResource(R.string.export_error_msg)
    val copiedMsg = stringResource(R.string.copied_msg)
    val clearedMsg = stringResource(R.string.cleared_msg)

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonPayload = viewModel.buildExportJson()
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        } ?: error("Output stream unavailable")
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(
                    if (saved) exportSuccessMsg else exportErrorMsg
                )
            }
        }
    }

    val launchExport: () -> Unit = {
        exportLauncher.launch("AI-World-chat.json")
    }

    val launchShare: () -> Unit = {
        val transcript = viewModel.buildShareTranscript()
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AI World — Chat History")
            putExtra(Intent.EXTRA_TEXT, transcript)
        }
        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.share_history_button)))
    }

    if (currentTab == AiWorldTab.IDENTITY) {
        BackHandler {
            currentTab = AiWorldTab.CHAT
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                AiWorldTopBar(
                    messageCount = messages.size,
                    onExportHistoryClick = launchExport
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        NavigationBarItem(
                            selected = currentTab == AiWorldTab.CHAT,
                            onClick = { currentTab = AiWorldTab.CHAT },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == AiWorldTab.CHAT) {
                                        Icons.Rounded.ChatBubble
                                    } else {
                                        Icons.Outlined.ChatBubbleOutline
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_chat)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_chat_tab")
                        )
                        NavigationBarItem(
                            selected = currentTab == AiWorldTab.IDENTITY,
                            onClick = { currentTab = AiWorldTab.IDENTITY },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == AiWorldTab.IDENTITY) {
                                        Icons.Rounded.Info
                                    } else {
                                        Icons.Outlined.Info
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_identity)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_identity_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NavigationRailItem(
                            selected = currentTab == AiWorldTab.CHAT,
                            onClick = { currentTab = AiWorldTab.CHAT },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == AiWorldTab.CHAT) {
                                        Icons.Rounded.ChatBubble
                                    } else {
                                        Icons.Outlined.ChatBubbleOutline
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_chat)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_chat_rail")
                        )
                        NavigationRailItem(
                            selected = currentTab == AiWorldTab.IDENTITY,
                            onClick = { currentTab = AiWorldTab.IDENTITY },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == AiWorldTab.IDENTITY) {
                                        Icons.Rounded.Info
                                    } else {
                                        Icons.Outlined.Info
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_identity)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_identity_rail")
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        when (currentTab) {
                            AiWorldTab.CHAT -> {
                                ChatScreen(
                                    messages = messages,
                                    generationState = generationState,
                                    onSendMessage = viewModel::sendMessage,
                                    onRetry = viewModel::retryFailedMessage,
                                    onDismissError = viewModel::dismissError,
                                    onExportHistoryClick = launchExport,
                                    onClearChatClick = { showClearDialog = true },
                                    onShowMessageCopied = {
                                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                    }
                                )
                            }

                            AiWorldTab.IDENTITY -> {
                                val jsonPreview = remember(messages) {
                                    viewModel.buildExportJson()
                                }
                                IdentityHistoryScreen(
                                    messages = messages,
                                    exportJsonPreview = jsonPreview,
                                    onExportHistoryClick = launchExport,
                                    onShareHistoryClick = launchShare,
                                    onClearChatClick = { showClearDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.clear_dialog_title),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_dialog_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearChatHistory()
                        scope.launch { snackbarHostState.showSnackbar(clearedMsg) }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_clear_button")
                ) {
                    Text(stringResource(R.string.clear_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.testTag("cancel_clear_button")
                ) {
                    Text(stringResource(R.string.clear_dialog_cancel))
                }
            }
        )
    }
}
