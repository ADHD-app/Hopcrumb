import AppIntents
import Foundation

/// Opens Brain dump with the keyboard up (docs/plans/WIDGETS.md W4): Siri / Spotlight ("Brain dump in Hopcrumb"),
/// the Action button and the Control Center control. Compiled into both targets so the control can draw it; it runs in
/// the **app** process, where `iOSApp` sets [handler] to the Kotlin entry point. No App Group needed.
struct OpenBrainDumpIntent: AppIntent {
    static var title: LocalizedStringResource = "Brain dump"
    static var description = IntentDescription("Open the brain dump in Hopcrumb, ready to type.")
    static var supportedModes: IntentModes = .foreground

    /// Set by the app at launch: `(text or nil) async`. Text is added to the draft first (never sorted on its own).
    nonisolated(unsafe) static var handler: ((String?) async -> Void)?

    init() {}

    func perform() async throws -> some IntentResult {
        await Self.handler?(nil)
        return .result()
    }
}

/// Shares text into the brain dump (W5): usable from the share sheet through Shortcuts, and by Siri. The text joins
/// the end of the draft and Brain dump opens with it; nothing is processed until the user taps Sort (AC-V2-4-3).
struct AddToBrainDumpIntent: AppIntent {
    static var title: LocalizedStringResource = "Add to brain dump"
    static var description = IntentDescription("Add text to your Hopcrumb brain dump and open it.")
    static var supportedModes: IntentModes = .foreground

    @Parameter(title: "Text", inputOptions: String.IntentInputOptions(multiline: true))
    var text: String

    init() {}

    func perform() async throws -> some IntentResult {
        await OpenBrainDumpIntent.handler?(text)
        return .result()
    }
}
