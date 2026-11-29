package com.mediavault.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQueueStateTest {

    private fun track(id: String) = PlayableTrack(
        id = id,
        title = "Track $id",
        subtitle = "General",
        sourceUri = "/$id.m4a",
        isLocal = true,
        isVideo = false
    )

    @Test
    fun insertPlayNextPlacesTracksRightAfterCurrentTrack() {
        val initial = PlaybackQueueState.fromTracks(
            tracks = listOf(track("1"), track("2"), track("3")),
            startIndex = 0
        )

        val updated = initial.insertPlayNext(listOf(track("A"), track("B")))

        assertEquals(listOf("1", "A", "B", "2", "3"), updated.orderedTracks.map { it.id })
        assertEquals("1", updated.currentTrack?.id)
        assertEquals(0, updated.orderPosition)
    }

    @Test
    fun appendToQueueAddsTracksAtEndPreservingCurrentPosition() {
        val initial = PlaybackQueueState.fromTracks(
            tracks = listOf(track("1"), track("2")),
            startIndex = 1
        )

        val updated = initial.appendToQueue(listOf(track("3"), track("4")))

        assertEquals(listOf("1", "2", "3", "4"), updated.orderedTracks.map { it.id })
        assertEquals("2", updated.currentTrack?.id)
        assertEquals(1, updated.orderPosition)
    }

    @Test
    fun insertPlayNextAndAppendStartQueueWhenInitiallyEmpty() {
        val empty = PlaybackQueueState()
        val fromNext = empty.insertPlayNext(listOf(track("1"), track("2")))
        val fromAppend = empty.appendToQueue(listOf(track("3")))

        assertEquals("1", fromNext.currentTrack?.id)
        assertEquals(2, fromNext.orderedTracks.size)
        assertEquals("3", fromAppend.currentTrack?.id)
        assertEquals(1, fromAppend.orderedTracks.size)
    }

    @Test
    fun withRepeatModeSetsExactModeDirectly() {
        val initial = PlaybackQueueState.fromTracks(listOf(track("1")))
        assertEquals(RepeatMode.ONE, initial.withRepeatMode(RepeatMode.ONE).repeatMode)
        assertEquals(RepeatMode.ALL, initial.withRepeatMode(RepeatMode.ALL).repeatMode)
        assertEquals(RepeatMode.OFF, initial.withRepeatMode(RepeatMode.OFF).repeatMode)
    }
}
