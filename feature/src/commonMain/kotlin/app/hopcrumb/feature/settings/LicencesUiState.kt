package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable

/** Licences screen: library and model licence texts (plan §7.3). */
@Immutable
data class LicencesUiState(
    val entries: List<LicenceEntry> = emptyList(),
    val expandedIds: Set<String> = emptySet(),
)

/** One library or model; [text] is the licence text (data, not UI copy). */
@Immutable
data class LicenceEntry(val id: String, val name: String, val licenceName: String, val text: String)

sealed interface LicencesEvent {
    data object Back : LicencesEvent
    data class ToggleEntry(val id: String) : LicencesEvent
}
