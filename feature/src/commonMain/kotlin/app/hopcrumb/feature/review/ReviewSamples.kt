package app.hopcrumb.feature.review

internal object ReviewSamples {
    val populated = ReviewUiState(
        rows = listOf(
            ReviewRow(1, "Clean my room"),
            ReviewRow(2, "Reply to Sam about Saturday"),
            ReviewRow(3, "Book the dentist"),
        ),
    )
    val streaming = ReviewUiState(rows = listOf(ReviewRow(1, "Clean my room")), streaming = true)
    val streamingEmpty = ReviewUiState(streaming = true)
    val nothingDetected = ReviewUiState(rows = listOf(ReviewRow(1, "sort out the garage thing")), nothingDetected = true)
    val empty = ReviewUiState()
    val withUndo = populated.copy(undo = ReviewUndo(id = 7, kind = ReviewUndoKind.TASK_REMOVED))
}
