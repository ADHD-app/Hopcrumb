package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.LocalModelRole
import app.hopcrumb.ai.core.LocalTierGate

/** FULL: instructions + three examples. COMPACT: instructions + the first example only (plan §6.6.3 item 5). */
enum class PromptVariant { FULL, COMPACT }

enum class PromptStyle { MESSAGES, SINGLE_BLOCK }

/** GGUF_EMBEDDED for Llamatik (always); CHATML only for the contingency engines of §6.6.4. */
enum class ChatTemplate { GGUF_EMBEDDED, CHATML }

data class ModelLicense(
    val name: String,
    val url: String,
    /** Licence text shipped in the app (About → Licences, AC-F10-11). */
    val bundledTextAsset: String?,
    val attribution: String?,
)

sealed interface ModelSource {
    /** Channel A (Android, hopcrumb.modelDelivery=aipack). */
    data class PlayAiPack(val packName: String) : ModelSource

    /** Channel C (iOS Background Assets). */
    data class AppleAssetPack(val id: String) : ModelSource

    /** Channels B / D (R2). */
    data class Http(val url: String) : ModelSource

    /** Build-time fetch only (`scripts/fetch-models.sh`); the app never contacts Hugging Face (D-22). */
    data class HuggingFace(val repo: String, val commit: String, val file: String) : ModelSource
}

/** Plan §6.7. Changing the model is a manifest edit plus an eval run. */
data class ModelManifestEntry(
    val id: String,
    /** Settings → About only. */
    val displayName: String,
    /** Bump to force a re-download. */
    val version: String,
    val role: LocalModelRole,
    val fileName: String,
    /** Exact byte length. */
    val sizeBytes: Long,
    /** Lower-case hex; null = unknown (never installs outside debug side-loading). */
    val sha256: String?,
    val license: ModelLicense,
    val minTotalRamBytes: Long,
    /** Context length the app actually passes to the engine. Small models and mobile RAM keep this at 2048. */
    val contextTokens: Int,
    /**
     * Native context the model advertises, when larger than [contextTokens]. Informational only —
     * it is deliberately NOT passed to llama.cpp, which would allocate the full KV cache up front.
     */
    val nativeContextTokens: Int? = null,
    val sampling: Sampling,
    val promptVariant: PromptVariant,
    val promptStyle: PromptStyle,
    /** "/no_think" for Qwen3, else null. */
    val userTurnSuffix: String?,
    val chatTemplate: ChatTemplate,
    val sources: List<ModelSource>,
)

/** The manifest: a primary and a low-RAM entry chosen by the RAM gate (plan §6.3.2), plus alternatives for S6. */
class ModelManifest(val entries: List<ModelManifestEntry>, private val primaryId: String, private val lowRamId: String) {
    init {
        require(byId(primaryId)?.role == LocalModelRole.PRIMARY) { "primary $primaryId" }
        require(byId(lowRamId)?.role == LocalModelRole.LOW_RAM) { "lowRam $lowRamId" }
    }

    val primary: ModelManifestEntry get() = byId(primaryId)!!
    val lowRam: ModelManifestEntry get() = byId(lowRamId)!!

    fun entry(role: LocalModelRole): ModelManifestEntry = when (role) {
        LocalModelRole.PRIMARY -> primary
        LocalModelRole.LOW_RAM -> lowRam
    }

    fun byId(id: String?): ModelManifestEntry? = entries.firstOrNull { it.id == id }

    companion object {
        private val LFM_LICENSE_PRIMARY = ModelLicense(
            name = "LFM Open License v1.0",
            url = "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE",
            // Compose resource in :core:designsystem, shown in About → Licences (LicenceCatalog.LFM_TEXT_FILE). Both repos
            // ship the same text; scripts/fetch-models.sh checks it and puts it beside the files for the bucket.
            bundledTextAsset = "files/licences/lfm-open-license-v1.0.txt",
            // §4(d): no NOTICE file in either repo (checked 2026-11-15), so no attribution line beyond the licence copy.
            attribution = null,
        )
        private val LFM_LICENSE_SMALL = LFM_LICENSE_PRIMARY.copy(
            url = "https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/blob/657e078c94084481950a2d555a941481f715536b/LICENSE",
        )
        private fun apache(url: String) = ModelLicense("Apache-2.0", url, bundledTextAsset = null, attribution = null)

        /** LFM2.5 vendor settings (plan §6.6.2): temperature 0.1, top-k 50, repetition penalty 1.05. */
        private val LFM_SAMPLING = Sampling(temperature = 0.1f, topK = 50, topP = null, repeatPenalty = 1.05f)

        /** TODO(S6): Qwen3 sampling is "set in S6"; null temperature = the PromptSpec's value meanwhile. */
        private val QWEN_SAMPLING = Sampling(temperature = null, topK = 20, topP = 0.8f, repeatPenalty = 1.05f)

        /** LFM3 vendor defaults (Oct 2026): same temperature/top-k as LFM2.5, repetition penalty 1.1. */
        private val LFM3_SAMPLING = Sampling(temperature = 0.1f, topK = 50, topP = null, repeatPenalty = 1.1f)

        // sizeBytes / sha256 / commit: Hugging Face API file listing (lfs.oid = SHA-256), read 2026-11-13. They match the
        // plan's sizes (731 / 229 / 1107 / 397 MB). promptVariant COMPACT because Llamatik 2.2.2 has no KV prefix reuse on
        // the JSON-schema path (plan §6.6.3 item 6); S1 re-measures FULL vs COMPACT on devices.
        val LFM2_5_1_2B_INSTRUCT = ModelManifestEntry(
            id = "lfm2.5-1.2b-instruct-q4_k_m",
            displayName = "LFM2.5 1.2B Instruct (Q4_K_M)",
            version = "1",
            role = LocalModelRole.PRIMARY,
            fileName = "LFM2.5-1.2B-Instruct-Q4_K_M.gguf",
            sizeBytes = 730_895_168L,
            sha256 = "b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5",
            license = LFM_LICENSE_PRIMARY,
            minTotalRamBytes = LocalTierGate.PRIMARY_TOTAL_RAM,
            contextTokens = 2048,
            sampling = LFM_SAMPLING,
            promptVariant = PromptVariant.COMPACT,
            promptStyle = PromptStyle.MESSAGES,
            userTurnSuffix = null,
            chatTemplate = ChatTemplate.GGUF_EMBEDDED,
            sources = listOf(
                ModelSource.PlayAiPack("helper_primary"),
                ModelSource.AppleAssetPack("helper_primary"), // TODO(S5b): confirm the asset pack id
                // TODO(S5): ModelSource.Http("https://<owner domain>/v1/LFM2.5-1.2B-Instruct-Q4_K_M.gguf") if R2 is used
                ModelSource.HuggingFace(
                    repo = "LiquidAI/LFM2.5-1.2B-Instruct-GGUF",
                    commit = "8ed288026e23958ad9dfa92d53ed773a8eee7125",
                    file = "LFM2.5-1.2B-Instruct-Q4_K_M.gguf",
                ),
            ),
        )

        val LFM2_5_350M = ModelManifestEntry(
            id = "lfm2.5-350m-q4_k_m",
            displayName = "LFM2.5 350M (Q4_K_M)",
            version = "1",
            role = LocalModelRole.LOW_RAM,
            fileName = "LFM2.5-350M-Q4_K_M.gguf",
            sizeBytes = 229_312_224L,
            sha256 = "7e6f72643caafc9a68256686638c4d7916f2cec76d1df478d4c3ddcd95a6aed4",
            license = LFM_LICENSE_SMALL,
            minTotalRamBytes = LocalTierGate.MIN_TOTAL_RAM,
            contextTokens = 2048,
            sampling = LFM_SAMPLING,
            promptVariant = PromptVariant.COMPACT,
            promptStyle = PromptStyle.MESSAGES,
            userTurnSuffix = null,
            chatTemplate = ChatTemplate.GGUF_EMBEDDED,
            sources = listOf(
                ModelSource.PlayAiPack("helper_small"),
                ModelSource.AppleAssetPack("helper_small"), // TODO(S5b): confirm the asset pack id
                ModelSource.HuggingFace(
                    repo = "LiquidAI/LFM2.5-350M-GGUF",
                    commit = "657e078c94084481950a2d555a941481f715536b",
                    file = "LFM2.5-350M-Q4_K_M.gguf",
                ),
            ),
        )

        /**
         * LFM3 1.7B (Oct 2026) — a drop-in-worthy PRIMARY upgrade recorded as an ALTERNATIVE only.
         * It is in [ALL] for discovery/comparison, but [CURRENT] still points at LFM2.5 1.2B: the
         * larger checkpoint needs its own eval run and an exact checksum before it can ship.
         *
         * The HF card advertises 262144 native tokens; [nativeContextTokens] records that, while
         * [contextTokens] stays at the app-wide 2048 cap (a 256K llama.cpp context would not fit a
         * phone's RAM). sha256 and the pinned commit are TODO until the exact HF listing is checked;
         * a null checksum means `ModelManager` refuses installation outside debug side-loading.
         */
        val LFM3_1_7B = ModelManifestEntry(
            id = "lfm3-1.7b-q4_k_m",
            displayName = "LFM3 1.7B (Q4_K_M)",
            version = "1",
            role = LocalModelRole.PRIMARY,
            fileName = "LFM3-1.7B-Q4_K_M.gguf",
            // TODO: confirm the exact byte length from the Hugging Face file listing.
            sizeBytes = 1_100_000_000L,
            // TODO: fill from lfs.oid once the pinned commit is chosen (never ship an unknown checksum outside debug).
            sha256 = null,
            license = LFM_LICENSE_PRIMARY, // same LFM Open License v1.0 ($10M revenue threshold)
            minTotalRamBytes = LocalTierGate.PRIMARY_TOTAL_RAM,
            contextTokens = 2048, // app cap; the model's 262144 native window is recorded below
            nativeContextTokens = 262144,
            sampling = LFM3_SAMPLING,
            promptVariant = PromptVariant.COMPACT,
            promptStyle = PromptStyle.MESSAGES,
            userTurnSuffix = null,
            chatTemplate = ChatTemplate.GGUF_EMBEDDED,
            sources = listOf(
                ModelSource.HuggingFace(
                    repo = "LiquidAI/LFM3-1.7B-GGUF",
                    // TODO: pin the exact Hugging Face commit (40 hex) before any hosted delivery.
                    commit = "TODO",
                    file = "LFM3-1.7B-Q4_K_M.gguf",
                ),
            ),
        )

        val QWEN3_1_7B = ModelManifestEntry(
            id = "qwen3-1.7b-q4_k_m",
            displayName = "Qwen3 1.7B (Q4_K_M)",
            version = "1",
            role = LocalModelRole.PRIMARY,
            fileName = "Qwen3-1.7B-Q4_K_M.gguf",
            sizeBytes = 1_107_409_472L,
            sha256 = "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897",
            license = apache("https://huggingface.co/Qwen/Qwen3-1.7B/blob/main/LICENSE"),
            minTotalRamBytes = LocalTierGate.PRIMARY_TOTAL_RAM, // TODO(S1): re-check the 5.2 GiB class on A4 (1306 MB runtime)
            contextTokens = 2048,
            sampling = QWEN_SAMPLING,
            promptVariant = PromptVariant.COMPACT,
            promptStyle = PromptStyle.MESSAGES,
            userTurnSuffix = "/no_think", // UNVERIFIED soft switch; the grammar's leading "{" already blocks a think block
            chatTemplate = ChatTemplate.GGUF_EMBEDDED,
            sources = listOf(
                ModelSource.HuggingFace(
                    repo = "unsloth/Qwen3-1.7B-GGUF",
                    commit = "d7f544eead698dbd1f15126ef60b45a1e1933222",
                    file = "Qwen3-1.7B-Q4_K_M.gguf",
                ),
            ),
        )

        val QWEN3_0_6B = ModelManifestEntry(
            id = "qwen3-0.6b-q4_k_m",
            displayName = "Qwen3 0.6B (Q4_K_M)",
            version = "1",
            role = LocalModelRole.LOW_RAM,
            fileName = "Qwen3-0.6B-Q4_K_M.gguf",
            sizeBytes = 396_705_472L,
            sha256 = "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a",
            license = apache("https://huggingface.co/Qwen/Qwen3-0.6B/blob/main/LICENSE"),
            minTotalRamBytes = LocalTierGate.MIN_TOTAL_RAM,
            contextTokens = 2048,
            sampling = QWEN_SAMPLING,
            promptVariant = PromptVariant.COMPACT,
            promptStyle = PromptStyle.MESSAGES,
            userTurnSuffix = "/no_think",
            chatTemplate = ChatTemplate.GGUF_EMBEDDED,
            sources = listOf(
                ModelSource.HuggingFace(
                    repo = "unsloth/Qwen3-0.6B-GGUF",
                    commit = "50968a4468ef4233ed78cd7c3de230dd1d61a56b",
                    file = "Qwen3-0.6B-Q4_K_M.gguf",
                ),
            ),
        )

        private val ALL = listOf(
            LFM2_5_1_2B_INSTRUCT, LFM2_5_350M, LFM3_1_7B, QWEN3_1_7B, QWEN3_0_6B,
        )

        /** The shipped manifest: LFM2.5 pair (plan §6.7 defaults). */
        val CURRENT = ModelManifest(ALL, primaryId = LFM2_5_1_2B_INSTRUCT.id, lowRamId = LFM2_5_350M.id)

        /** The Apache-2.0 alternative pair, for S6 comparisons. */
        val QWEN_ALTERNATIVE = ModelManifest(ALL, primaryId = QWEN3_1_7B.id, lowRamId = QWEN3_0_6B.id)
    }
}
