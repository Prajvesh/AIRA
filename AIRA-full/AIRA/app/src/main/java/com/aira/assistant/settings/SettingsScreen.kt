package com.aira.assistant.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aira.assistant.ui.theme.AiraBlack
import com.aira.assistant.ui.theme.AiraCyan
import com.aira.assistant.ui.theme.AiraNavy
import com.aira.assistant.ui.theme.AiraNavyLight
import com.aira.assistant.ui.theme.AiraTextMuted
import com.aira.assistant.ui.theme.AiraTextPrimary

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = AiraTextPrimary,
    unfocusedTextColor = AiraTextPrimary,
    focusedBorderColor = AiraCyan,
    unfocusedBorderColor = AiraCyan.copy(alpha = 0.3f),
    cursorColor = AiraCyan,
    focusedLabelColor = AiraCyan,
    unfocusedLabelColor = AiraTextMuted
)

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = AiraCyan,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp)
    )
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onClearChat: () -> Unit,
    vm: SettingsViewModel = viewModel()
) {
    BackHandler(onBack = onBack)
    val ui by vm.ui.collectAsStateWithLifecycle()

    var url by remember { mutableStateOf(vm.ui.value.backendUrl) }
    var token by remember { mutableStateOf(vm.ui.value.token) }
    var newMemory by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var editText by remember { mutableStateOf("") }
    var chatCleared by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AiraBlack, AiraNavy, AiraBlack)))
            .systemBarsPadding()
            .imePadding()
    ) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("← Back", color = AiraCyan) }
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, color = AiraTextPrimary)
                }
            }

            item {
                Section("AI backend")
                Text(
                    "AIRA talks to your own backend (see the backend folder). The AI provider's secret key stays on that server, never in this app.",
                    color = AiraTextMuted, style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("Backend address (https://…)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = token, onValueChange = { token = it },
                    label = { Text("App token") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
                    visualTransformation = PasswordVisualTransformation()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.saveBackend(url, token) }) { Text("Save", color = AiraCyan) }
                    ui.message?.let { Text(it, color = AiraTextMuted) }
                }
            }

            item {
                Section("Voice")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Speak replies aloud", color = AiraTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = ui.voiceReplies, onCheckedChange = vm::setVoiceReplies)
                }
                Text(
                    "Wake word (\"Hey AIRA\"): not available yet. AIRA only listens after you tap the mic, and stops when you leave the app.",
                    color = AiraTextMuted, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            item {
                Section("Saved memory")
                Text(
                    "Things you asked AIRA to remember (say \"remember that …\"). These are sent to your backend with each question so answers can use them. You can edit or delete them here.",
                    color = AiraTextMuted, style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newMemory, onValueChange = { newMemory = it },
                        label = { Text("Add something to remember") },
                        singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors()
                    )
                    TextButton(onClick = { vm.addMemory(newMemory); newMemory = "" }) { Text("Add", color = AiraCyan) }
                }
            }

            if (ui.memories.isEmpty()) {
                item { Text("Nothing saved yet.", color = AiraTextMuted, modifier = Modifier.padding(top = 8.dp)) }
            }
            items(ui.memories, key = { it.id }) { m ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(AiraNavyLight, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    if (editingId == m.id) {
                        OutlinedTextField(
                            value = editText, onValueChange = { editText = it },
                            modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                        )
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { editingId = null }) { Text("Cancel", color = AiraTextMuted) }
                            TextButton(onClick = { vm.updateMemory(m.id, editText); editingId = null }) {
                                Text("Save", color = AiraCyan)
                            }
                        }
                    } else {
                        Text(m.text, color = AiraTextPrimary)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { editingId = m.id; editText = m.text }) { Text("Edit", color = AiraCyan) }
                            TextButton(onClick = { vm.deleteMemory(m.id) }) { Text("Delete", color = AiraTextMuted) }
                        }
                    }
                }
            }

            item {
                Section("Privacy and data")
                Text(
                    "• Microphone: used only after you tap the mic; stops when you leave the app.\n" +
                        "• Contacts: asked for only when you name a person to call or message.\n" +
                        "• Calls and WhatsApp messages always ask you to confirm, and you press the final send/call button yourself.\n" +
                        "• Settings, token, memory and chat history are stored encrypted on this phone.\n" +
                        "• Your questions (and saved memory) go to your own backend when you ask something that isn't a phone command.",
                    color = AiraTextMuted, style = MaterialTheme.typography.bodyLarge
                )
                TextButton(onClick = { onClearChat(); chatCleared = true }) {
                    Text(if (chatCleared) "Conversation cleared" else "Clear conversation history", color = AiraCyan)
                }
                Text("AIRA 0.2.0", color = AiraTextMuted, modifier = Modifier.padding(vertical = 24.dp))
            }
        }
    }
}
