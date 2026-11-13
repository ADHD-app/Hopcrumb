package app.hopcrumb.core.designsystem.a11y

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

actual fun Modifier.exposeTestTagsInWindow(): Modifier = this.semantics { testTagsAsResourceId = true }
