package com.example.steps.shared

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Wrapped by `ContentView` in iosApp. */
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
