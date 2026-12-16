package site.hellodeepak.telos

import org.junit.Assert.*
import org.junit.Test

class LensMotionTest {
    @Test fun restingLensCentersAndMirrors() {
        for (index in 0..4) {
            val lens = LensMotion.follow(index.toFloat(), index.toFloat(), null)
            val position = lens.bounds(350f, 60f, 5, false)
            val mirrored = lens.bounds(350f, 60f, 5, true)
            assertEquals(35f + 70f * index, position.center.x, .01f)
            assertEquals(350f - position.center.x, mirrored.center.x, .01f)
            assertTrue(position.height > 60f)
        }
    }

    @Test fun stretchCoversBothNeighborsAndRecovers() {
        val resting = LensMotion.follow(2f, 2f, null).bounds(350f, 60f, 5, false)
        val moving = LensMotion.follow(2.8f, 2.2f, null).bounds(350f, 60f, 5, false)
        val dragged = LensMotion.follow(0f, 0f, 2.5f).bounds(350f, 60f, 5, false)
        assertEquals(moving, dragged)
        assertTrue(moving.left < 175f && moving.right > 245f)
        assertTrue(moving.width > resting.width && moving.height < resting.height)
        assertEquals(1f, LensMotion.follow(4f, 0f, null).stretch, .001f)
    }
}
