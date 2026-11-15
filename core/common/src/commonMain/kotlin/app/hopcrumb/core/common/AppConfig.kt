package app.hopcrumb.core.common

/**
 * Build flags supplied by the app entry points (androidApp BuildConfig, iOS startShared) and bound in Koin.
 * Shared modules have no BuildConfig (plan §4.3 rule 7).
 */
data class AppConfig(
    val isDebug: Boolean,
    val versionName: String,
    val includeNano: Boolean,
    val localTierEnabled: Boolean,
    val modelDelivery: ModelDelivery,
    /**
     * Folder URL serving the model files at `<url>/<fileName>` for [ModelDelivery.HTTP] (plan §6.8, the owner's bucket).
     * Null or blank: no HTTP channel; a release build then offers no helper download.
     */
    val modelBaseUrl: String? = null,
)

/** How the LOCAL model reaches the device (D-10). */
enum class ModelDelivery {
    /** Play AI packs (Android, hopcrumb.modelDelivery=aipack). */
    AI_PACK,

    /** Resumable SHA-256-verified HTTP download from R2 (hopcrumb.modelDelivery=http). */
    HTTP,

    /** Apple-hosted Background Assets (iOS). Not built yet (S5b needs a paid Apple account). */
    APPLE_ASSET_PACK,
    ;

    companion object {
        fun fromGradleValue(value: String): ModelDelivery = when (value.lowercase()) {
            "aipack" -> AI_PACK
            "http" -> HTTP
            else -> error("Unknown hopcrumb.modelDelivery '$value'")
        }
    }
}
