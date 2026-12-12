package com.aira.assistant.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aira.assistant.R
import com.aira.assistant.settings.SettingsScreen
import com.aira.assistant.ui.components.AiraOrb
import com.aira.assistant.ui.theme.AiraBlack
import com.aira.assistant.ui.theme.AiraBlue
import com.aira.assistant.ui.theme.AiraCyan
import com.aira.assistant.ui.theme.AiraNavy
import com.aira.assistant.ui.theme.AiraNavyLight
import com.aira.assistant.ui.theme.AiraTextMuted
import com.aira.assistant.ui.theme.AiraTextPrimary

@Composable
fun HomeScreen(vm: HomeViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Privacy: never keep listening or speaking once the app leaves the screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) vm.stopAll()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.onMicClick() else vm.onMicPermissionDenied() }

    val extraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> vm.onPermissionResult(granted) }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            if (e is UiEvent.RequestPermission) extraPermission.launch(e.permission)
        }
    }

    val onMic = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.onMicClick() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(ui.messages.size, ui.partial.isNotEmpty()) {
        val count = ui.messages.size + if (ui.partial.isNotEmpty()) 1 else 0
        listState.animateScrollToItem((count - 1).coerceAtLeast(0))
    }

    if (showSettings) {
        SettingsScreen(onBack = { showSettings = false }, onClearChat = vm::clearConversation)
    } else Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AiraBlack, AiraNavy, AiraBlack)))
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {

            TopBar(
                language = ui.language,
                onLanguage = vm::onLanguage,
                onSettings = { showSettings = true }
            )

            Box(
                Modifier.fillMaxWidth().height(220.dp),
                contentAlignment = Alignment.Center
            ) { AiraOrb(state = ui.state) }

            Text(
                text = ui.state.label,
                style = MaterialTheme.typography.labelMedium,
                color = AiraCyan,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ui.messages, key = { it.id }) { MessageBubble(it) }
                if (ui.partial.isNotEmpty()) {
                    item(key = "partial") {
                        MessageBubble(ChatMessage(-1, ui.partial, true), dim = true)
                    }
                }
            }

            ui.confirm?.let { c ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .border(BorderStroke(1.dp, AiraCyan.copy(alpha = 0.6f)), RoundedCornerShape(14.dp))
                        .background(AiraNavyLight, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(c.prompt, color = AiraTextPrimary, style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { vm.onConfirm(false) }) { Text("No", color = AiraTextMuted) }
                        TextButton(onClick = { vm.onConfirm(true) }) { Text("Yes", color = AiraCyan) }
                    }
                }
            }

            ui.notice?.let { n ->
                NoticeBar(
                    notice = n,
                    onDismiss = vm::dismissNotice,
                    onAction = { openSettingsFor(context, n.action) }
                )
            }

            InputBar(
                value = input,
                onValueChange = { input = it },
                onSend = { vm.onSend(input); input = "" },
                onMic = onMic,
                listening = ui.state == AssistantState.Listening
            )
        }
    }

}

private fun openSettingsFor(context: Context, action: NoticeAction) {
    val intent = when (action) {
        NoticeAction.AppSettings -> Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        NoticeAction.TtsSettings -> Intent("com.android.settings.TTS_SETTINGS")
        NoticeAction.None -> return
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun NoticeBar(notice: Notice, onDismiss: () -> Unit, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(AiraNavyLight, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            notice.text,
            color = AiraTextPrimary,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        if (notice.action != NoticeAction.None) {
            TextButton(onClick = onAction) { Text("Open settings", color = AiraCyan) }
        }
        TextButton(onClick = onDismiss) { Text("✕", color = AiraTextMuted) }
    }
}

@Composable
private fun TopBar(
    language: AiraLanguage,
    onLanguage: (AiraLanguage) -> Unit,
    onSettings: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp)
                .border(2.dp, Brush.linearGradient(listOf(AiraCyan, AiraBlue)), CircleShape),
            contentAlignment = Alignment.Center
        ) { Box(Modifier.size(12.dp).background(AiraCyan, CircleShape)) }

        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text("AIRA", style = MaterialTheme.typography.headlineMedium, color = AiraTextPrimary)
            Text(
                "Your personal AI assistant",
                style = MaterialTheme.typography.labelMedium,
                color = AiraTextMuted
            )
        }

        Box {
            Text(
                text = language.label,
                color = AiraCyan,
                modifier = Modifier
                    .border(BorderStroke(1.dp, AiraCyan.copy(alpha = 0.5f)), RoundedCornerShape(20.dp))
                    .clickable { menu = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = AiraNavy
            ) {
                AiraLanguage.entries.forEach { l ->
                    DropdownMenuItem(
                        text = { Text(l.label, color = AiraTextPrimary) },
                        onClick = { onLanguage(l); menu = false }
                    )
                }
            }
        }

        Spacer(Modifier.size(8.dp))
        Box(
            Modifier.size(40.dp).clickable(onClick = onSettings),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_settings), "Settings", tint = AiraTextMuted)
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage, dim: Boolean = false) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Text(
            text = m.text,
            color = AiraTextPrimary,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .alpha(if (dim) 0.6f else 1f)
                .background(
                    if (m.fromUser) Brush.linearGradient(listOf(AiraBlue.copy(alpha = 0.55f), AiraCyan.copy(alpha = 0.35f)))
                    else Brush.linearGradient(listOf(AiraNavyLight, AiraNavy)),
                    RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun InputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit,
    listening: Boolean
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Type a command…", color = AiraTextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AiraTextPrimary,
                unfocusedTextColor = AiraTextPrimary,
                focusedBorderColor = AiraCyan,
                unfocusedBorderColor = AiraCyan.copy(alpha = 0.3f),
                cursorColor = AiraCyan,
                focusedContainerColor = AiraNavy.copy(alpha = 0.6f),
                unfocusedContainerColor = AiraNavy.copy(alpha = 0.6f)
            ),
            trailingIcon = {
                Icon(
                    painterResource(R.drawable.ic_send), "Send",
                    tint = AiraCyan,
                    modifier = Modifier.clickable(onClick = onSend).padding(8.dp)
                )
            }
        )
        Spacer(Modifier.size(10.dp))
        Box(
            Modifier
                .size(56.dp)
                .shadow(if (listening) 18.dp else 8.dp, CircleShape, ambientColor = AiraCyan, spotColor = AiraCyan)
                .background(
                    Brush.linearGradient(
                        if (listening) listOf(Color(0xFFFF4081), AiraBlue) else listOf(AiraCyan, AiraBlue)
                    ),
                    CircleShape
                )
                .clickable(onClick = onMic),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_mic), "Microphone", tint = Color.White)
        }
    }
}
