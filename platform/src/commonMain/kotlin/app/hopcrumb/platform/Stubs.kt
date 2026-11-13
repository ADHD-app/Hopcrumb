package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.port.PlusProduct
import app.hopcrumb.core.domain.port.PurchaseOutcome
import app.hopcrumb.core.domain.port.PurchaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Billing is not built yet (Play Billing / StoreKit arrive in Phase 7 / 13, plan §8.4). Always free; every store call
 * reports [PurchaseOutcome.StoreUnavailable] so the paywall shows its "can't reach the store" state.
 */
class UnavailablePurchaseRepository : PurchaseRepository {
    override val entitlement: StateFlow<Entitlement> =
        MutableStateFlow(Entitlement(plus = false, purchasedAt = null, lastVerifiedAt = null, pending = false)).asStateFlow()

    override suspend fun loadProduct(): PlusProduct? = null
    override suspend fun purchasePlus(): PurchaseOutcome = PurchaseOutcome.StoreUnavailable
    override suspend fun restore(): PurchaseOutcome = PurchaseOutcome.StoreUnavailable
    override suspend fun refresh() = Unit
}

/** Voice input is on the cut line (OD-15) and not built yet: no mic button anywhere. */
class UnavailableSpeechToText : SpeechToText {
    override val isAvailable: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override suspend fun listen(onPartial: (String) -> Unit): SpeechResult = SpeechResult.Unavailable
    override fun stop() = Unit
}

/**
 * In-app review is not wired yet (Play In-App Review on Android; on iOS `AppStore.requestReview` is Swift-only and
 * arrives with `NativeStoreBridge`). Does nothing, as the contract allows.
 */
class NoOpReviewPrompter : ReviewPrompter {
    override suspend fun request() = Unit
}
