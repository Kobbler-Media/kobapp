package dev.kobbler.kobplayer.ui

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerDragsTest {

    @Test
    fun aDragIsReadFromItsFirstDirectionAndWhereItBegan() {
        val up = Offset(3f, -20f)
        val across = Offset(-20f, 5f)
        assertEquals(DragKind.Brightness, dragKind(100f, up, 900f))
        assertEquals(DragKind.Volume, dragKind(800f, up, 900f))
        assertEquals(null, dragKind(450f, up, 900f))
        for (x in listOf(100f, 450f, 800f)) assertEquals(DragKind.Sideways, dragKind(x, across, 900f))
    }

    @Test
    fun theRimIsLeftToTheSystem() {
        assertTrue(startsInside(Offset(24f, 200f), 900f, 400f, 24f))
        for (at in listOf(Offset(10f, 200f), Offset(890f, 200f), Offset(450f, 10f), Offset(450f, 390f))) assertFalse(startsInside(at, 900f, 400f, 24f), "$at")
    }

    @Test
    fun aScrubCrossesFiveMinutesOrAShortTitleWhole() {
        assertEquals(750_000, scrubTarget(600_000, 0.5f, 7_200_000))
        assertEquals(0, scrubTarget(60_000, -0.9f, 7_200_000))
        assertEquals(7_200_000, scrubTarget(7_190_000, 0.5f, 7_200_000))
        assertEquals(60_000, scrubTarget(0, 0.5f, 120_000))
    }

    @Test
    fun aVolumeDragRestsAtFullBeforeItBoosts() {
        val detent = VolumeDetent()
        assertEquals(1f, detent.drag(0.95f, 0.1f, 2f))
        assertEquals(1f, detent.drag(1f, 0.02f, 2f))
        val boosted = detent.drag(1f, 0.05f, 2f)
        assertTrue(boosted > 1f && boosted < 1.2f, "$boosted")
        assertEquals(1f, detent.drag(1.05f, -0.1f, 2f))
        detent.release()
        assertEquals(0.9f, detent.drag(1f, -0.1f, 2f), 0.001f)
    }

    @Test
    fun aPlayerWithNoBoostHasNoRest() {
        assertEquals(1f, VolumeDetent().drag(0.95f, 0.1f, 1f))
        assertEquals(0.5f, VolumeDetent().drag(0.4f, 0.1f, 1f), 0.001f)
    }
}
