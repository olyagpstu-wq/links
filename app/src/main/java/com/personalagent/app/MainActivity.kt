package com.personalagent.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.personalagent.app.agent.AgentController
import com.personalagent.app.agent.GeminiClient
import kotlinx.coroutines.MainScope

class MainActivity : ComponentActivity() {

    // --- Put your own free Gemini API key here. Get one at https://aistudio.google.com/app/apikey
    private val GEMINI_API_KEY = "PUT_YOUR_GEMINI_API_KEY_HERE"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AgentScreen(apiKey = GEMINI_API_KEY)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(apiKey: String) {   
    val scope = rememberCoroutineScope()

    var commandText by remember { mutableStateOf("") }
    val log = remember { mutableStateListOf<String>() }
    var isRunning by remember { mutableStateOf(false) }
    var confirmQuestion by remember { mutableStateOf<String?>(null) }
    var confirmCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val controller = remember {
        AgentController(
            geminiClient = GeminiClient(apiKey),
            onLog = { msg -> log.add(msg) },
            onNeedsConfirmation = { question, onYes, onNo ->
                confirmQuestion = question
                confirmCallback = { approved -> if (approved) onYes() else onNo() }
            },
            onFinished = { summary ->
                log.add("FINISHED: $summary")
                isRunning = false
            }
        )
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) commandText = spoken
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Personal Agent — Stage 1") })
    }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            // Live screen-access indicator (always visible per the safety requirement)
            val accessibilityOn = com.personalagent.app.service.ScreenAgentAccessibilityService.instance != null
            AssistChip(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                label = {
                    Text(
                        if (accessibilityOn) "Screen access: ON (tap to manage)"
                        else "Screen access: OFF — tap to enable in Settings"
                    )
                }
            )

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Type a command") },
                    enabled = !isRunning
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = !isRunning,
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                        speechLauncher.launch(intent)
                    }
                ) {
                    Text("🎤") // Large, simple mic trigger for Stage 1
                }
            }

            Spacer(Modifier.height(12.dp))

            Row {
                Button(
                    enabled = !isRunning && commandText.isNotBlank(),
                    onClick = {
                        isRunning = true
                        log.clear()
                        controller.run(commandText, scope)
                    }
                ) { Text("Start") }

                Spacer(Modifier.width(8.dp))

                OutlinedButton(
                    enabled = isRunning,
                    onClick = { controller.stop() }
                ) { Text("STOP") }
            }

            Spacer(Modifier.height(16.dp))
            Text("Activity log:", style = MaterialTheme.typography.titleMedium)
            Divider()

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(log) { entry ->
                    Text(entry, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }
    }

    // Confirmation dialog — blocks the loop until the user answers (safety requirement:
    // confirm before send/pay/delete-type actions).
    confirmQuestion?.let { question ->
        AlertDialog(
            onDismissRequest = { /* must choose explicitly */ },
            title = { Text("Confirm action") },
            text = { Text(question) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCallback?.invoke(true)
                    confirmQuestion = null
                }) { Text("Yes, proceed") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmCallback?.invoke(false)
                    confirmQuestion = null
                }) { Text("No, cancel") }
            }
        )
    }
}
