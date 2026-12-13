package com.oursecretnotes.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oursecretnotes.app.data.AuthRepository
import com.oursecretnotes.app.ui.theme.OurSecretNotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OurSecretNotesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ConnectionCheckScreen()
                }
            }
        }
    }
}

/** Phase 1 test screen: proves the app can reach Firebase and sign in silently. */
@Composable
private fun ConnectionCheckScreen() {
    var status by remember { mutableStateOf<Status>(Status.Loading) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        status = Status.Loading
        status = try {
            Status.Ok(AuthRepository.ensureSignedIn())
        } catch (e: Exception) {
            Status.Failed(e.message ?: e.toString())
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("💌", fontSize = 56.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Our secret notes",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(24.dp))

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = when (status) {
                    is Status.Ok -> MaterialTheme.colorScheme.tertiaryContainer
                    is Status.Failed -> MaterialTheme.colorScheme.primaryContainer
                    Status.Loading -> MaterialTheme.colorScheme.secondaryContainer
                }
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (val s = status) {
                    Status.Loading -> {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Connecting to Firebase…")
                    }
                    is Status.Ok -> {
                        Text("Connected ✓", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("This phone's private ID starts with", textAlign = TextAlign.Center)
                        Text(s.uid.take(6), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                    is Status.Failed -> {
                        Text("Couldn't connect 😢", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(s.message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { attempt++ }) { Text("Try again") }
                    }
                }
            }
        }
    }
}

private sealed interface Status {
    data object Loading : Status
    data class Ok(val uid: String) : Status
    data class Failed(val message: String) : Status
}
