package com.eta.preciseclock.ui

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Single peer-selection authority. Never use predictive targetPage as selected state. */
internal class ShellSelection(private val pager: PagerState, private val scope: CoroutineScope) {
    var selectedIndex by mutableIntStateOf(pager.currentPage)
        private set
    private var isNavigating by mutableStateOf(false)
    private var generation = 0
    private var activeJob: Job? = null

    fun select(target: Int) {
        if (target !in 0 until pager.pageCount) return
        val token = ++generation
        activeJob?.cancel()
        selectedIndex = target
        isNavigating = true
        activeJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                // Four peers: direct switch, while the existing bar animates its own indicator.
                pager.scrollToPage(target)
            } finally {
                if (token == generation) {
                    isNavigating = false
                    selectedIndex = pager.currentPage
                    activeJob = null
                }
            }
        }
        activeJob?.start()
    }

    fun sync(page: Int) { if (!isNavigating) selectedIndex = page }

    fun userTakeover() {
        ++generation
        activeJob?.cancel()
        activeJob = null
        isNavigating = false
        selectedIndex = pager.currentPage
    }
}

@Composable
internal fun rememberShellSelection(pager: PagerState): ShellSelection {
    val scope = rememberCoroutineScope()
    val selection = remember(pager, scope) { ShellSelection(pager, scope) }
    LaunchedEffect(pager, selection) {
        snapshotFlow { pager.currentPage }.collect { selection.sync(it) }
    }
    LaunchedEffect(pager, selection) {
        pager.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) selection.userTakeover()
        }
    }
    DisposableEffect(selection) { onDispose { selection.userTakeover() } }
    return selection
}
