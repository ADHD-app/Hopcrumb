package com.example.steps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.example.steps.shared.App

/** Edge-to-edge and predictive back (manifest `enableOnBackInvokedCallback`; Navigation 3 handles back). */
class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Test tags become resource ids so UI Automator / e2e tools can find them.
            App(modifier = Modifier.semantics { testTagsAsResourceId = true })
        }
    }
}
