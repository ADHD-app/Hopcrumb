import AppIntents

/// App Shortcuts for Siri, Spotlight and the Action button (docs/plans/WIDGETS.md W4). No setup by the user.
struct HopcrumbShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: OpenBrainDumpIntent(),
            phrases: [
                "Brain dump in \(.applicationName)",
                "Open my brain dump in \(.applicationName)",
            ],
            shortTitle: "Brain dump",
            systemImageName: "square.and.pencil"
        )
        AppShortcut(
            intent: AddToBrainDumpIntent(),
            phrases: ["Add to my brain dump in \(.applicationName)"],
            shortTitle: "Add to brain dump",
            systemImageName: "text.badge.plus"
        )
    }
}
