import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

/// Focus timer on the lock screen and in the Dynamic Island (docs/plans/FOCUS_LOCK_SCREEN.md §4.1, §7.3).
/// Calm by design: the same colours in overtime, never red; at zero the timer counts up with "Time's up. No rush."
/// With "Show the step on the lock screen" off, Kotlin sends no step or task text and the title is "Focus timer".
struct FocusLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusActivityAttributes.self) { context in
            FocusLockScreenView(state: context.state, isStale: context.isStale)
                .activityBackgroundTint(Palette.card)
                .activitySystemActionForegroundColor(Palette.ink)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image("Mark").resizable().scaledToFit().frame(width: 36, height: 24).accessibilityHidden(true)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    FocusTimerText(state: context.state, isStale: context.isStale)
                        .font(.title3.monospacedDigit().weight(.semibold))
                        .foregroundStyle(Palette.coral)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 8) {
                        FocusLines(state: context.state, isStale: context.isStale, onDark: true)
                        FocusButtons(state: context.state, isStale: context.isStale, onDark: true)
                    }
                }
            } compactLeading: {
                Image("Mark").resizable().scaledToFit().frame(width: 22, height: 14).accessibilityHidden(true)
            } compactTrailing: {
                FocusTimerText(state: context.state, isStale: context.isStale)
                    .monospacedDigit()
                    .foregroundStyle(Palette.coral)
                    .frame(maxWidth: 44)
            } minimal: {
                Image("Mark").resizable().scaledToFit().frame(width: 20, height: 13).accessibilityLabel(Text("Focus timer"))
            }
        }
    }
}

enum Palette {
    static let card = Color(red: 1.0, green: 0.965, blue: 0.925)        // Cream #FFF6EC
    static let ink = Color(red: 0.090, green: 0.196, blue: 0.290)       // Ink #17324A
    static let coral = Color(red: 1.0, green: 0.478, blue: 0.314)       // Coral #FF7A50
    static let peach = Color(red: 1.0, green: 0.690, blue: 0.541)       // Peach #FFB08A
}

/// Whether the countdown has passed its end: overtime is shown counting up, never as a failure.
func isOvertime(_ state: FocusActivityAttributes.ContentState, _ isStale: Bool) -> Bool {
    !state.paused && (isStale || state.endAt <= Date())
}

struct FocusLockScreenView: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool
    @Environment(\.isLuminanceReduced) private var isLuminanceReduced

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .center, spacing: 12) {
                Image("Mark").resizable().scaledToFit().frame(width: 40, height: 26).accessibilityHidden(true)
                FocusLines(state: state, isStale: isStale, onDark: false)
                Spacer(minLength: 4)
                ZStack {
                    if !state.paused && !isOvertime(state, isStale) && !isLuminanceReduced {
                        ProgressView(timerInterval: state.startedAt...state.endAt, countsDown: true) { EmptyView() } currentValueLabel: { EmptyView() }
                            .progressViewStyle(.circular)
                            .tint(Palette.coral)
                            .frame(width: 30, height: 30)
                    }
                }
                FocusTimerText(state: state, isStale: isStale)
                    .font(.title2.monospacedDigit().weight(.semibold))
                    .foregroundStyle(Palette.ink)
            }
            StepDots(state: state, isStale: isStale)
            FocusButtons(state: state, isStale: isStale, onDark: false)
        }
        .padding(16)
    }
}

struct FocusLines: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool
    let onDark: Bool

    private var ink: Color { onDark ? .white : Palette.ink }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(state.showStepText && !state.stepText.isEmpty ? state.stepText : String(localized: "Focus timer"))
                .font(.headline)
                .lineLimit(2)
                .foregroundStyle(ink)
            if let secondary {
                Text(secondary).font(.subheadline).lineLimit(1).foregroundStyle(ink.opacity(0.7))
            }
        }
    }

    private var secondary: String? {
        if state.paused {
            return state.showStepText && !state.taskTitle.isEmpty ? String(localized: "Paused · \(state.taskTitle)") : String(localized: "Paused")
        }
        if isOvertime(state, isStale) { return String(localized: "Time's up. No rush.") }
        return state.showStepText && !state.taskTitle.isEmpty ? state.taskTitle : nil
    }
}

/// Running: a system-drawn countdown. Paused: the static remaining time. After zero: `.timer` style counts up from
/// the end date on its own, so no update is needed at the moment it crosses zero.
struct FocusTimerText: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool

    var body: some View {
        Group {
            if state.paused {
                Text(Self.mmss(state.remainingSec))
            } else if isOvertime(state, isStale) {
                Text(state.endAt, style: .timer)
            } else {
                Text(timerInterval: state.startedAt...state.endAt, countsDown: true)
            }
        }
        .accessibilityLabel(accessibility)
    }

    private var accessibility: Text {
        if state.paused {
            let s = max(0, state.remainingSec)
            return Text("Paused, \(s / 60) minutes \(s % 60) seconds left")
        }
        if isOvertime(state, isStale) { return Text("Time's up. No rush.") }
        return Text("Time left")
    }

    static func mmss(_ seconds: Int) -> String {
        let s = max(0, seconds)
        return String(format: "%d:%02d", s / 60, s % 60)
    }
}

/// "Done around 4:35 PM" in the phone's own clock format (docs/plans/TIME_BLINDNESS.md §4.4); nil hides it.
/// Not shown in overtime, where the card already says "Time's up. No rush."
func finishText(_ state: FocusActivityAttributes.ContentState, _ isStale: Bool) -> String? {
    guard state.showStepText, !state.paused, !isOvertime(state, isStale), let finishAt = state.finishAt else { return nil }
    return String(localized: "Done around \(finishAt.formatted(date: .omitted, time: .shortened))")
}

/// "Step 2 of 6 · Done around 4:35 PM": one dot per step, done steps Coral, the current one a Coral ring, the rest
/// Peach. The finish time sits on this row because the title line next to the timer is too narrow for it.
struct StepDots: View {
    let state: FocusActivityAttributes.ContentState
    var isStale: Bool = false

    var body: some View {
        if state.stepCount <= 1, let finish = finishText(state, isStale) {
            Text(finish)
                .font(.caption)
                .foregroundStyle(Palette.ink.opacity(0.7))
        } else if state.stepCount > 1 {
            HStack(spacing: 4) {
                ForEach(0..<min(state.stepCount, 12), id: \.self) { i in
                    Group {
                        if i == state.stepIndex {
                            Circle().strokeBorder(Palette.coral, lineWidth: 2)
                        } else {
                            Circle().fill(i < state.stepsDone || i < state.stepIndex ? Palette.coral : Palette.peach.opacity(0.6))
                        }
                    }
                    .frame(width: 8, height: 8)
                }
                Text(stepLine)
                    .font(.caption)
                    .lineLimit(1)
                    .foregroundStyle(Palette.ink.opacity(0.7))
                    .padding(.leading, 4)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(stepLine))
        }
    }

    private var stepLine: String {
        let step = String(localized: "Step \(state.stepIndex + 1) of \(state.stepCount)")
        guard let finish = finishText(state, isStale) else { return step }
        return "\(step) · \(finish)"
    }
}

/// Running: Done · +5 min · Pause. Paused: Resume · Done. Overtime: Done · +5 min. Each runs in the app process.
struct FocusButtons: View {
    let state: FocusActivityAttributes.ContentState
    let isStale: Bool
    let onDark: Bool

    var body: some View {
        HStack(spacing: 8) {
            if state.paused {
                button("Resume", "RESUME", primary: true)
                button("Done", "DONE", primary: false)
            } else if isOvertime(state, isStale) {
                button("Done", "DONE", primary: true)
                button("+5 min", "PLUS_FIVE", primary: false)
            } else {
                button("Done", "DONE", primary: true)
                button("+5 min", "PLUS_FIVE", primary: false)
                button("Pause", "PAUSE", primary: false)
            }
        }
    }

    private func button(_ title: LocalizedStringResource, _ action: String, primary: Bool) -> some View {
        Button(intent: FocusActionIntent(taskId: state.taskId, stepId: state.stepId, action: action)) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .frame(maxWidth: .infinity, minHeight: 32)
        }
        .buttonStyle(.plain)
        .foregroundStyle(primary ? Color.white : (onDark ? Color.white : Palette.ink))
        .background(primary ? Palette.coral : (onDark ? Color.white.opacity(0.15) : Palette.peach.opacity(0.35)), in: Capsule())
        .accessibilityLabel(Text(title))
    }
}

#if DEBUG
private extension FocusActivityAttributes.ContentState {
    static func sample(paused: Bool = false, overtime: Bool = false, showStepText: Bool = true) -> Self {
        let now = Date()
        let end = overtime ? now.addingTimeInterval(-40) : now.addingTimeInterval(240)
        return .init(
            taskId: "t1", stepId: "s2", stepText: showStepText ? "Put all visible trash in the bag" : "",
            taskTitle: showStepText ? "Clean my room" : "", showStepText: showStepText,
            startedAt: end.addingTimeInterval(-300), endAt: end, paused: paused, remainingSec: paused ? 140 : 240,
            stepIndex: 1, stepCount: 5, stepsDone: 1,
            finishAt: showStepText && !paused && !overtime ? end.addingTimeInterval(900) : nil
        )
    }
}

#Preview("Lock screen", as: .content, using: FocusActivityAttributes()) {
    FocusLiveActivity()
} contentStates: {
    FocusActivityAttributes.ContentState.sample()
    FocusActivityAttributes.ContentState.sample(paused: true)
    FocusActivityAttributes.ContentState.sample(overtime: true)
    FocusActivityAttributes.ContentState.sample(showStepText: false)
}

#Preview("Island expanded", as: .dynamicIsland(.expanded), using: FocusActivityAttributes()) {
    FocusLiveActivity()
} contentStates: {
    FocusActivityAttributes.ContentState.sample()
}

#Preview("Island compact", as: .dynamicIsland(.compact), using: FocusActivityAttributes()) {
    FocusLiveActivity()
} contentStates: {
    FocusActivityAttributes.ContentState.sample()
}
#endif
