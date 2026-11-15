import Foundation
import FoundationModels
import Shared

/// `generate()` payload; field names are the JSON contract with Kotlin `BridgeRequest` (:ai:provider-apple).
private struct BridgeRequest: Decodable {
    let instructions: String
    let prompt: String
    let outputKind: String
    let temperature: Double
    let maxTokens: Int
    let localeTag: String
}

/// `NativeLlmBridge` over Apple Foundation Models (plan §6.4.2), iOS 26 SDK. Verified against
/// FoundationModels.swiftinterface in Xcode 26.6 (iPhoneOS26.5.sdk): `SystemLanguageModel.default.availability`,
/// `supportsLocale(_:)`, `contextSize` (back-deployed to 26.0), `LanguageModelSession(instructions:)`,
/// `prewarm(promptPrefix:)`, `streamResponse(to:generating:options:)` → snapshots with `rawContent.jsonString`,
/// `GenerationOptions(temperature:maximumResponseTokens:)`, `LanguageModelSession.GenerationError` cases.
///
/// Foreground only; never the Private Cloud Compute model (scripts/check-privacy.sh fails on its type name). Swift 5 language mode (the Kotlin listener is not Sendable).
final class FoundationModelsBridge: NSObject, NativeLlmBridge {

    private let lock = NSLock()
    /// The session `prewarm` created; used once by the next request with the same instructions (prefix cache).
    private var warm: (instructions: String, session: LanguageModelSession)?

    func statusJson(localeTag: String) -> String {
        let model = SystemLanguageModel.default
        var status: String
        switch model.availability {
        case .available: status = "available"
        case .unavailable(.deviceNotEligible): status = "deviceNotEligible"
        case .unavailable(.appleIntelligenceNotEnabled): status = "appleIntelligenceNotEnabled"
        case .unavailable(.modelNotReady): status = "modelNotReady"
        case .unavailable: status = "unknown" // a reason added after the iOS 26 SDK
        }
        if status == "available", !model.supportsLocale(Locale(identifier: localeTag)) { status = "unsupportedLocale" }
        let contextSize = model.contextSize
        let os = ProcessInfo.processInfo.operatingSystemVersion
        return "{\"status\":\"\(status)\",\"contextSize\":\(contextSize),\"os\":\"\(os.majorVersion).\(os.minorVersion)\"}"
    }

    func prewarm(instructions: String) {
        let session = LanguageModelSession(instructions: instructions)
        session.prewarm()
        lock.lock()
        warm = (instructions, session)
        lock.unlock()
    }

    func generate(requestJson: String, listener: NativeLlmListener) -> NativeCancelHandle {
        let job = Task {
            do {
                let req = try JSONDecoder().decode(BridgeRequest.self, from: Data(requestJson.utf8))
                // One request per session: the 4,096-token window is per session and the transcript would grow.
                let session = takeWarmSession(for: req.instructions) ?? LanguageModelSession(instructions: req.instructions)
                let options = GenerationOptions(temperature: req.temperature, maximumResponseTokens: req.maxTokens)
                switch req.outputKind {
                case "steps": try await stream(StepListOut.self, session, req.prompt, options, listener)
                case "smallerSteps": try await stream(SmallerStepsOut.self, session, req.prompt, options, listener)
                case "nudge": try await stream(NudgeOut.self, session, req.prompt, options, listener)
                case "tasks": try await stream(TaskListOut.self, session, req.prompt, options, listener)
                default: listener.onError(code: "badRequest", message: "outputKind \(req.outputKind)")
                }
            } catch is CancellationError {
                // cancelled from Kotlin: stay silent
            } catch {
                if Task.isCancelled { return }
                listener.onError(code: Self.code(for: error), message: error.localizedDescription)
            }
        }
        return CancelHandle { job.cancel() }
    }

    private func takeWarmSession(for instructions: String) -> LanguageModelSession? {
        lock.lock()
        defer { lock.unlock() }
        guard let w = warm, w.instructions == instructions else { return nil }
        warm = nil
        return w.session
    }

    private func stream<T: Generable>(
        _ type: T.Type,
        _ session: LanguageModelSession,
        _ prompt: String,
        _ options: GenerationOptions,
        _ listener: NativeLlmListener
    ) async throws {
        var last = "{}"
        for try await snapshot in session.streamResponse(to: prompt, generating: type, options: options) {
            if Task.isCancelled { return }
            last = snapshot.rawContent.jsonString
            listener.onSnapshot(json: last)
        }
        if Task.isCancelled { return }
        listener.onDone(json: last)
    }

    /// `LanguageModelSession.GenerationError` → the bridge code that Kotlin `AppleErrorMapping` reads.
    static func code(for error: Error) -> String {
        guard let e = error as? LanguageModelSession.GenerationError else {
            return error is DecodingError ? "badRequest" : "other"
        }
        switch e {
        case .exceededContextWindowSize: return "exceededContextWindowSize"
        case .assetsUnavailable: return "assetsUnavailable"
        case .guardrailViolation: return "guardrailViolation"
        case .unsupportedGuide: return "unsupportedGuide"
        case .unsupportedLanguageOrLocale: return "unsupportedLanguageOrLocale"
        case .decodingFailure: return "decodingFailure"
        case .rateLimited: return "rateLimited"
        case .concurrentRequests: return "concurrentRequests"
        case .refusal: return "refusal"
        @unknown default: return "other"
        }
    }
}
