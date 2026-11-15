import ActivityKit
import SwiftUI
import WidgetKit

/// Focus timer on the lock screen and in the Dynamic Island (docs/plans/FOCUS_LOCK_SCREEN.md §4.1, §7.3).
/// Calm by design: the same colours in overtime, never red; at zero the timer counts up with "Time's up. No rush."
struct FocusLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusActivityAttributes.self) { context in
            FocusLockScreenView(state: context.state, isStale: context.isStale)
                .activityBackgroundTint(Palette.card)
                .activitySystemActionForegroundColor(Palette.ink)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image("Mark").resizable().scaledToFit().frame(width: 36, height: 24)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    FocusTimerText(state: context.state, isStale: context.isStale)
                        .font(.title3.monospacedDigit().weight(.semibold))
                }
                DynamicIslandExpandedRegion(.bottom) {
                    FocusLines(state: context.state, isStale: context.isStale)
                }
            } compactLeading: {
                Image("Mark").resizable().scaledToFit().frame(width: 22, height: 14)
            } compactTrailing: {
                FocusTimerText(state: context.state, isStale: context.isStale)
                    .monospacedDigit()
                    .frame(maxWidth: 44)
            } minimal: {
                Image("Mark").resizable().scaledToFit().frame(width: 20, height: 13)
            }
        }
    }
}

private enum Palette {
    static let card = Color(red: 1.0, green: 0.965, blue: 0.925)        // Cream #FFF6EC
    static let ink = Color(red: 0.090, green: 0.196, blue: 0.290)       // Ink #17324A
    static let coral = Color(red: 1.0, green: 0.478, blue: 0.314)       // Coral #FF7A50
    static let peach = Color(red: 1.0, green: 0.690, blue: 0.541)       // Peach #FFB08A
}

struct FocusLockScreenView: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            Image("Mark").resizable().scaledToFit().frame(width: 40, height: 26).accessibilityHidden(true)
            FocusLines(state: state, isStale: isStale)
            Spacer(minLength: 4)
            FocusTimerText(state: state, isStale: isStale)
                .font(.title2.monospacedDigit().weight(.semibold))
                .foregroundStyle(Palette.ink)
        }
        .padding(16)
    }
}

struct FocusLines: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(state.showStepText ? state.stepText : String(localized: "Focus timer"))
                .font(.headline)
                .lineLimit(2)
                .foregroundStyle(Palette.ink)
            if let secondary {
                Text(secondary).font(.subheadline).lineLimit(1).foregroundStyle(Palette.ink.opacity(0.7))
            }
        }
    }

    private var secondary: String? {
        if state.paused { return state.showStepText ? String(localized: "Paused · \(state.taskTitle)") : String(localized: "Paused") }
        if isStale || state.endAt <= Date() { return String(localized: "Time's up. No rush.") }
        return state.showStepText ? state.taskTitle : nil
    }
}

/// Running: a system-drawn countdown. Paused: the static remaining time. After zero: `.timer` style counts up from
/// the end date on its own, so no update is needed at the moment it crosses zero.
struct FocusTimerText: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool

    var body: some View {
        if state.paused {
            Text(Self.mmss(state.remainingSec))
        } else if isStale || state.endAt <= Date() {
            Text(state.endAt, style: .timer)
        } else {
            Text(timerInterval: state.startedAt...state.endAt, countsDown: true)
        }
    }

    static func mmss(_ seconds: Int) -> String {
        let s = max(0, seconds)
        return String(format: "%d:%02d", s / 60, s % 60)
    }
}
