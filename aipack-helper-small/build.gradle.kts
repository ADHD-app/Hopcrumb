// Plan §6.8 channel A: on-demand Play AI pack "helper_small". Holds only the model file (AI packs may not contain code):
// src/main/assets/LFM2.5-350M-Q4_K_M.gguf, git-ignored and placed by `scripts/fetch-models.sh --aipacks`.
// KEEP IN SYNC with ModelManifest.kt (ModelSource.PlayAiPack("helper_small")).
plugins {
    alias(libs.plugins.android.ai.pack)
}

aiPack {
    packName = "helper_small"
    dynamicDelivery {
        deliveryType = "on-demand"
    }
}
