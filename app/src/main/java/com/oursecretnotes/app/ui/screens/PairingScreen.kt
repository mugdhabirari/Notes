package com.oursecretnotes.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oursecretnotes.app.data.PairingRepository
import com.oursecretnotes.app.ui.AppViewModel

@Composable
fun PairingScreen(vm: AppViewModel) {
    val myCode by vm.myCode.collectAsState()
    val uid by vm.uid.collectAsState()
    val pairs by vm.myPairs.collectAsState()
    val busy by vm.busy.collectAsState()
    var input by remember { mutableStateOf("") }

    val pending = pairs.filter { it.status == "pending" }
    val waitingForThem = pending.firstOrNull { p -> uid?.let { p.confirmed[it] } == true }
    val waitingForMe = pending.firstOrNull { p -> uid?.let { p.confirmed[it] } != true }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Link your phones 💞", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Each of you types the other phone's code. After that, only these two phones can see what you share.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))

        // My code
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Your code")
                Spacer(Modifier.height(6.dp))
                if (myCode == null) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                } else {
                    Text(
                        myCode!!.chunked(3).joinToString(" "),
                        fontSize = 36.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace, letterSpacing = 4.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("Show this to the other person", style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(20.dp))

        // Status hints
        when {
            waitingForThem != null -> Hint("⏳ Waiting for ${namesOther(waitingForThem.names, uid)} to type your code…")
            waitingForMe != null -> Hint("💌 ${namesOther(waitingForMe.names, uid)} typed your code! Now type theirs to finish.")
        }

        // Their code
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Their code")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = PairingRepository.normalize(it).take(6) },
                    singleLine = true,
                    placeholder = { Text("ABC123") },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, letterSpacing = 4.sp,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (input.length == 6) vm.submitPartnerCode(input) }),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.submitPartnerCode(input) },
                    enabled = input.length == 6 && !busy && myCode != null,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Link")
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.shapes.medium)
            .padding(14.dp),
    )
    Spacer(Modifier.height(20.dp))
}

private fun namesOther(names: Map<String, String>, uid: String?) =
    names.entries.firstOrNull { it.key != uid }?.value ?: "the other phone"
