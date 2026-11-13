import Foundation
import Shared

/// `NativeCancelHandle` (plan §12.3): returned by every long-running bridge call; Kotlin calls `cancel()` when its
/// collector is cancelled. Idempotent.
final class CancelHandle: NSObject, NativeCancelHandle {
    private let lock = NSLock()
    private var onCancel: (() -> Void)?

    init(_ onCancel: @escaping () -> Void) {
        self.onCancel = onCancel
    }

    func cancel() {
        lock.lock()
        let action = onCancel
        onCancel = nil
        lock.unlock()
        action?()
    }
}
