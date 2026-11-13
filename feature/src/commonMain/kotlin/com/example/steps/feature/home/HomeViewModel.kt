package com.example.steps.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** S0 skeleton: lists open tasks straight from Room. The Home feature replaces this with ObserveHome. */
class HomeViewModel(tasks: TaskRepository) : ViewModel() {
    val state: StateFlow<HomeUiState> = tasks
        .observeTasks(setOf(TaskStatus.INBOX, TaskStatus.READY, TaskStatus.IN_PROGRESS))
        .map { HomeUiState(loading = false, tasks = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())
}

data class HomeUiState(val loading: Boolean = true, val tasks: List<Task> = emptyList())
