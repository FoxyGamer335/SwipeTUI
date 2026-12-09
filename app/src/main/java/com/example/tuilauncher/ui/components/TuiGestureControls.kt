package com.example.tuilauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.tuilauncher.data.AppViewMode
import kotlin.math.abs

@Stable
class TuiSelectionState {
    var isSelectionMode by mutableStateOf(false)
    var selectedIndex by mutableIntStateOf(0)

    fun exit() {
        isSelectionMode = false
    }
}

@Composable
fun rememberTuiSelectionState(
    itemCount: Int,
    viewMode: AppViewMode,
    listState: LazyListState,
    gridState: LazyGridState,
    resetKey: Any? = null
): TuiSelectionState {
    val state = remember { TuiSelectionState() }

    if (resetKey != null) {
        LaunchedEffect(resetKey) {
            state.isSelectionMode = false
            state.selectedIndex = 0
        }
    }

    LaunchedEffect(itemCount) {
        if (itemCount <= 0) {
            state.isSelectionMode = false
            state.selectedIndex = 0
        } else if (state.selectedIndex >= itemCount) {
            state.selectedIndex = itemCount - 1
        }
    }

    BackHandler(enabled = state.isSelectionMode) {
        state.isSelectionMode = false
    }

    LaunchedEffect(state.isSelectionMode, state.selectedIndex, viewMode) {
        if (state.isSelectionMode && itemCount > 0) {
            val idx = state.selectedIndex.coerceIn(0, itemCount - 1)
            if (viewMode == AppViewMode.GRID) {
                gridState.animateScrollToItem(idx)
            } else {
                listState.animateScrollToItem(idx)
            }
        }
    }

    return state
}

fun Modifier.tuiSelectionGestures(
    state: TuiSelectionState,
    itemCount: Int,
    viewMode: AppViewMode,
    columns: Int,
    listState: LazyListState,
    gridState: LazyGridState,
    onActivateSelected: (Int) -> Unit,
    onEmptyLongPress: (() -> Unit)? = null
): Modifier = composed {
    val curCount by rememberUpdatedState(itemCount)
    val curViewMode by rememberUpdatedState(viewMode)
    val curColumns by rememberUpdatedState(columns)
    val curActivate by rememberUpdatedState(onActivateSelected)
    val curEmptyLongPress by rememberUpdatedState(onEmptyLongPress)

    this
        .pointerInput(Unit) {
            var horizSum = 0f
            var handled = false
            detectHorizontalDragGestures(
                onDragStart = {
                    horizSum = 0f
                    handled = false
                },
                onHorizontalDrag = { _, dragAmount ->
                    if (state.isSelectionMode || handled) return@detectHorizontalDragGestures
                    horizSum += dragAmount
                    val count = curCount
                    if (abs(horizSum) > 45f && count > 0) {
                        val last = count - 1
                        state.selectedIndex = if (curViewMode == AppViewMode.GRID) {
                            val base = gridState.firstVisibleItemIndex
                            val offset = gridState.firstVisibleItemScrollOffset
                            val idx = if (offset > 20) base + curColumns else base
                            idx.coerceIn(0, last)
                        } else {
                            val base = listState.firstVisibleItemIndex
                            val offset = listState.firstVisibleItemScrollOffset
                            val idx = if (offset > 20) base + 1 else base
                            idx.coerceIn(0, last)
                        }
                        state.isSelectionMode = true
                        handled = true
                    }
                }
            )
        }
        .pointerInput(state.isSelectionMode) {
            if (state.isSelectionMode) {
                detectTapGestures(
                    onTap = { state.isSelectionMode = false },
                    onDoubleTap = {
                        if (curCount > 0) {
                            curActivate(state.selectedIndex.coerceIn(0, curCount - 1))
                        }
                    }
                )
            } else if (curEmptyLongPress != null) {
                detectTapGestures(
                    onLongPress = { curEmptyLongPress?.invoke() }
                )
            }
        }
        .pointerInput(state.isSelectionMode, viewMode, columns, itemCount) {
            if (state.isSelectionMode && itemCount > 0) {
                var totalDx = 0f
                var totalDy = 0f
                var stepped = false
                val thresholdPx = 42f
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                        stepped = false
                    },
                    onDrag = { _, dragAmount ->
                        if (stepped) return@detectDragGestures
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        val last = itemCount - 1

                        if (viewMode == AppViewMode.GRID) {
                            if (abs(totalDx) > thresholdPx || abs(totalDy) > thresholdPx) {
                                if (abs(totalDx) >= abs(totalDy)) {
                                    state.selectedIndex = if (totalDx > 0f) {
                                        (state.selectedIndex + 1).coerceAtMost(last)
                                    } else {
                                        (state.selectedIndex - 1).coerceAtLeast(0)
                                    }
                                } else {
                                    state.selectedIndex = if (totalDy > 0f) {
                                        (state.selectedIndex + columns).coerceAtMost(last)
                                    } else {
                                        (state.selectedIndex - columns).coerceAtLeast(0)
                                    }
                                }
                                stepped = true
                            }
                        } else {
                            if (abs(totalDy) > thresholdPx) {
                                state.selectedIndex = if (totalDy > 0f) {
                                    (state.selectedIndex + 1).coerceAtMost(last)
                                } else {
                                    (state.selectedIndex - 1).coerceAtLeast(0)
                                }
                                stepped = true
                            }
                        }
                    }
                )
            }
        }
}

fun Modifier.tuiVerticalCategorySwipe(
    itemCount: Int,
    currentIndex: Int,
    invertSwipe: Boolean,
    multiSwipe: Boolean,
    stepDp: Float,
    onSelectIndex: (Int) -> Unit
): Modifier = composed {
    val curCount by rememberUpdatedState(itemCount)
    val curIndex by rememberUpdatedState(currentIndex)
    val curInvert by rememberUpdatedState(invertSwipe)
    val curMulti by rememberUpdatedState(multiSwipe)
    val curStepDp by rememberUpdatedState(stepDp)
    val curOnSelect by rememberUpdatedState(onSelectIndex)

    this.pointerInput(Unit) {
        var dragSum = 0f
        var stepped = false
        detectVerticalDragGestures(
            onDragStart = {
                dragSum = 0f
                stepped = false
            },
            onVerticalDrag = { _, dragAmount ->
                if (!curMulti && stepped) return@detectVerticalDragGestures
                val count = curCount
                if (count <= 0) return@detectVerticalDragGestures
                val thresholdPx = curStepDp.dp.toPx()
                dragSum += dragAmount
                val idx = curIndex.coerceIn(0, count - 1)
                val goDown = if (curInvert) dragSum < -thresholdPx else dragSum > thresholdPx
                val goUp = if (curInvert) dragSum > thresholdPx else dragSum < -thresholdPx
                if (goDown) {
                    val nextIdx = if (idx < count - 1) idx + 1 else 0
                    curOnSelect(nextIdx)
                    dragSum = 0f
                    stepped = true
                } else if (goUp) {
                    val prevIdx = if (idx > 0) idx - 1 else count - 1
                    curOnSelect(prevIdx)
                    dragSum = 0f
                    stepped = true
                }
            }
        )
    }
}