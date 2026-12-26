// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.internal

import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.InputPointers
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class BatchInputArbiterTest {
    /** On a slow phone the timer fires before there are enough points to call it a gesture. */
    @Test fun keepsStartOfStrokeWhenTimerIsEarly() {
        Robolectric.setupService(LatinIME::class.java) // loads the settings
        val listener = object : BatchInputArbiter.BatchInputArbiterListener {
            override fun onStartBatchInput() {}
            override fun onUpdateBatchInput(aggregatedPointers: InputPointers, moveEventTime: Long) {}
            override fun onStartUpdateBatchInputTimer() {}
            override fun onEndBatchInput(aggregatedPointers: InputPointers, upEventTime: Long) {
                assertEquals(442, aggregatedPointers.xCoordinates[0])
                assertEquals(742, aggregatedPointers.xCoordinates[aggregatedPointers.pointerSize - 1])
            }
        }
        val arbiter = BatchInputArbiter(0, GestureStrokeRecognitionParams.DEFAULT)
        arbiter.setKeyboardGeometry(98, 650)
        arbiter.addDownEventPoint(442, 200, 10_000, 0, 1)
        arbiter.addMoveEventPoint(470, 200, 10_015, true, listener)
        arbiter.updateBatchInputByTimer(10_400, listener)
        arbiter.addMoveEventPoint(642, 200, 10_430, true, listener)
        arbiter.addMoveEventPoint(742, 200, 10_460, true, listener)
        assertTrue(arbiter.mayStartBatchInput(listener))
        assertTrue(arbiter.mayEndBatchInput(10_470, 1, listener))
    }

    /** A finger that slips over a half of the key is still a tap, not a word. */
    @Test fun slippedTapIsNotAGesture() {
        Robolectric.setupService(LatinIME::class.java)
        val points = GestureStrokeRecognitionPoints(0, GestureStrokeRecognitionParams.DEFAULT)
        points.setKeyboardGeometry(35, 220) // the density is 1
        points.addDownEventPoint(100, 100, 0, 5000)
        points.addEventPoint(106, 100, 10, true)
        points.addEventPoint(124, 100, 50, true)
        assertFalse(points.isStartOfAGesture)
        points.addEventPoint(140, 100, 70, true)
        assertTrue(points.isStartOfAGesture)
    }
}
