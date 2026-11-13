import FoundationModels

// Guided-generation schemas (plan §6.4.2). Property names are part of the JSON contract with :ai:core
// (IncrementalJsonParser / ReplyValidator) and count as model input, so they are English and short.

@Generable(description: "A task broken into tiny concrete steps")
struct StepListOut {
    @Guide(description: "Ordered steps. The first step takes under 2 minutes.", .minimumCount(2), .maximumCount(10))
    var steps: [StepOut]
}

@Generable(description: "One small visible action")
struct StepOut {
    @Guide(description: "Starts with a verb. 12 words or fewer.")
    var text: String
    @Guide(description: "Estimated whole minutes", .range(1...60))
    var min: Int
}

@Generable
struct SmallerStepsOut {
    @Guide(description: "Smaller steps that together do exactly the given step", .minimumCount(2), .maximumCount(4))
    var steps: [StepOut]
}

@Generable
struct NudgeOut {
    @Guide(description: "One sentence, 12 words or fewer, starting with a verb")
    var nudge: String
}

@Generable
struct TaskListOut {
    @Guide(description: "Separate tasks found in the text", .minimumCount(1), .maximumCount(12))
    var tasks: [TaskTitleOut]
}

@Generable
struct TaskTitleOut {
    @Guide(description: "8 words or fewer")
    var title: String
}
