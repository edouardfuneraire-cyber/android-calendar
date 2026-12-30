/*
 * Infomaniak Calendar - Android
 * Copyright (C) 2026 Infomaniak Network SA
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.infomaniak.calendar.components.days.layout

import androidx.compose.runtime.Immutable
import com.infomaniak.calendar.components.days.model.MINUTES_PER_DAY
import com.infomaniak.calendar.components.days.model.TimedEvent
import kotlin.math.max
import kotlin.math.min

/** The bounds of a timed event in the day column. Cards never cover each other. */
@Immutable
data class EventPlacement(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val visibleHeight: Float,
    val drawOrder: Float,
)

/**
 * Partition overlapping events into lanes. Every connected group gets enough equally sized
 * lanes for its peak concurrency, so simultaneous events are readable side by side.
 * Allocating lanes using drawn bounds also prevents short cards from covering neighbours.
 */
internal fun List<TimedEvent>.resolveOverlaps(
    layoutWidth: Float,
    pixelsPerMinute: Float,
    config: EventLayoutConfig,
): List<EventPlacement> {
    if (isEmpty()) return emptyList()

    val timelineHeight = MINUTES_PER_DAY * pixelsPerMinute
    val minHeight = min(config.minEventHeight, pixelsPerMinute * 24f)
    val frames = indices.map { index ->
        val event = this[index]
        val y = (event.startMinuteOfDay * pixelsPerMinute).coerceIn(0f, timelineHeight)
        val height = max(minHeight, event.durationMinutes * pixelsPerMinute - config.verticalSpacing)
            .coerceIn(0f, timelineHeight - y)
        LaneFrame(index, y, height)
    }.sortedWith(compareBy<LaneFrame> { it.y }.thenByDescending { it.height })

    val placements = MutableList(size) { EventPlacement(0f, 0f, 0f, 0f, 0f, 0f) }
    val group = mutableListOf<LaneFrame>()
    val laneEnds = mutableListOf<Float>()
    var groupEnd = 0f

    fun finishGroup() {
        if (group.isEmpty()) return
        val laneCount = laneEnds.size
        val gap = min(config.horizontalSpacing, layoutWidth / (2f * laneCount))
        val width = ((layoutWidth - gap * (laneCount - 1)) / laneCount).coerceAtLeast(0f)
        for (frame in group) {
            placements[frame.index] = EventPlacement(
                x = frame.lane * (width + gap),
                y = frame.y,
                width = width,
                height = frame.height,
                visibleHeight = frame.height,
                drawOrder = frame.lane.toFloat(),
            )
        }
        group.clear()
        laneEnds.clear()
    }

    for (frame in frames) {
        if (group.isNotEmpty() && frame.y >= groupEnd) finishGroup()
        if (group.isEmpty()) groupEnd = frame.y

        val free = laneEnds.indexOfFirst { it <= frame.y }
        frame.lane = if (free >= 0) free else laneEnds.size
        if (free >= 0) laneEnds[free] = frame.end else laneEnds.add(frame.end)
        group.add(frame)
        groupEnd = max(groupEnd, frame.end)
    }
    finishGroup()
    return placements
}

private data class LaneFrame(val index: Int, val y: Float, val height: Float, var lane: Int = 0) {
    val end: Float get() = y + height
}
