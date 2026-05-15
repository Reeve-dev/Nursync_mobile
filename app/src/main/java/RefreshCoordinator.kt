package com.example.nursync

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class RefreshCoordinator : ViewModel() {
    private val _refreshAll = MutableSharedFlow<Unit>(
        replay = 0, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val _refreshPage = MutableSharedFlow<Int>(
        replay = 0, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    val refreshAll: SharedFlow<Unit> get() = _refreshAll
    val refreshPage: SharedFlow<Int> get() = _refreshPage

    fun triggerAll() { _refreshAll.tryEmit(Unit) }
    fun triggerPage(index: Int) { _refreshPage.tryEmit(index) }
}
