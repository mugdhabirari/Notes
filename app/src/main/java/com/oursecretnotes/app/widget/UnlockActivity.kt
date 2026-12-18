package com.oursecretnotes.app.widget

import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.sync.Jobs
import kotlinx.coroutines.launch

/**
 * Opened by tapping the locked widget. Shows the phone's own face / fingerprint / PIN prompt,
 * and only if it's really you, shows the widget's notes and photos for [REVEAL_MS].
 * The widget locks again after that, or as soon as the screen turns off.
 */
class UnlockActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // the prompt survives rotation on its own

        // Weak biometrics include face unlock on most phones; the PIN / pattern is the backup.
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Set a screen lock on this phone so the widget can stay private", Toast.LENGTH_LONG).show()
            reveal()
            return
        }

        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = reveal()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finish()
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Our secret notes 💌")
                .setSubtitle("Unlock to see your notes")
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }

    private fun reveal() {
        val now = System.currentTimeMillis()
        val until = now + REVEAL_MS
        val prefs = Prefs(this)
        prefs.revealUntil = until
        val seen = WidgetCache.load(this).lastFromThem() ?: now
        if (seen > prefs.lastSeenTheirs) prefs.lastSeenTheirs = seen
        Jobs.relockWidgetAt(applicationContext, until)
        lifecycleScope.launch {
            OurWidget.redraw(applicationContext)
            finish()
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val REVEAL_MS = 60_000L
    }
}
