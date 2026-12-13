package com.oursecretnotes.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oursecretnotes.app.ui.screens.HomeScreen
import com.oursecretnotes.app.ui.screens.NicknameScreen
import com.oursecretnotes.app.ui.screens.PairingScreen

/** Decides which screen to show: nickname → pairing → home. */
@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val uid by vm.uid.collectAsState()
    val startError by vm.startError.collectAsState()
    val nickname by vm.nickname.collectAsState()
    val pairId by vm.pairId.collectAsState()
    val toast by vm.toast.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        toast?.let {
            snackbar.showSnackbar(it)
            vm.toast.value = null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) {
            when {
                startError != null -> CenterMessage("😢", startError!!, "Try again") { vm.start() }
                nickname == null -> NicknameScreen(onSave = vm::setNickname)
                uid == null -> CenterMessage("💌", "Connecting…", null) {}
                pairId == null -> PairingScreen(vm)
                else -> HomeScreen(vm)
            }
        }
    }
}

@Composable
fun CenterMessage(emoji: String, text: String, button: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 48.sp)
        Spacer(Modifier.height(12.dp))
        Text(text, textAlign = TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}
