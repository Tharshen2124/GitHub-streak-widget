package com.example.myapplication.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.CommitHistory
import com.example.myapplication.data.CommitStreakRepository
import com.example.myapplication.widget.CommitStreakWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommitStreakUiState(
    val history: CommitHistory,
    val hasToken: Boolean,
    val isRefreshing: Boolean = false,
)

class CommitStreakViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CommitStreakRepository(application)

    private val _state = MutableStateFlow(
        CommitStreakUiState(history = repository.loadCached(), hasToken = repository.hasToken),
    )
    val state: StateFlow<CommitStreakUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (_state.value.isRefreshing) return
        _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val outcome = repository.refresh()
            CommitStreakWidget.pushUpdate(getApplication())
            _state.update { it.copy(history = outcome.history, isRefreshing = false) }
        }
    }
}
