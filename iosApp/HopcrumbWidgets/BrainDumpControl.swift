import AppIntents
import SwiftUI
import WidgetKit

/// Control Center / Lock Screen / Action button control (docs/plans/WIDGETS.md W4): opens Brain dump, ready to type.
/// The intent runs in the app; the extension only draws the button, so no App Group is needed.
struct BrainDumpControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "app.hopcrumb.control.braindump") {
            ControlWidgetButton(action: OpenBrainDumpIntent()) {
                Label("Brain dump", systemImage: "square.and.pencil")
            }
        }
        .displayName("Brain dump")
        .description("Open Hopcrumb's brain dump, ready to type.")
    }
}
