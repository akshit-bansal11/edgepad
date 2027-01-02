package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureZoomTest {
    private val zoom = PictureZoom()

    private fun fit(
        areaW: Float,
        areaH: Float,
        screenW: Int,
        screenH: Int,
    ): Letterbox = checkNotNull(Letterbox.fit(areaW, areaH, screenW, screenH))

    @Test
    fun pinchKeepsTheFocusPointUnderTheFingers() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)

        val focusX = 250f
        val focusY = 400f
        val u = (focusX - base.left) / base.width
        val v = (focusY - base.top) / base.height

        zoom.pinch(factor = 2.5f, focusX = focusX, focusY = focusY, dx = 0f, dy = 0f)
        val first = checkNotNull(zoom.box)
        assertTrue(zoom.zoomed)
        assertEquals(2.5f, zoom.scale, 1e-4f)
        assertEquals(focusX, first.left + u * first.width, 1e-3f)
        assertEquals(focusY, first.top + v * first.height, 1e-3f)

        val dx = 100f
        val dy = 80f
        zoom.pinch(factor = 1.5f, focusX = focusX + dx, focusY = focusY + dy, dx = dx, dy = dy)
        val second = checkNotNull(zoom.box)
        assertEquals(3.75f, zoom.scale, 1e-4f)
        assertEquals(focusX + dx, second.left + u * second.width, 1e-3f)
        assertEquals(focusY + dy, second.top + v * second.height, 1e-3f)
    }

    @Test
    fun scaleClampsBetweenOneAndFiveAndReturnsExactBaseAtOne() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)

        zoom.pinch(factor = 10f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        assertEquals(5f, zoom.scale, 1e-4f)
        assertEquals(5000f, checkNotNull(zoom.box).width, 1e-3f)
        assertEquals(5000f, checkNotNull(zoom.box).height, 1e-3f)

        zoom.pinch(factor = 2f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        assertEquals(5f, zoom.scale, 1e-4f)

        zoom.pinch(factor = 0.1f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        assertFalse(zoom.zoomed)
        assertEquals(1f, zoom.scale, 1e-4f)
        assertSame(base, zoom.box)
    }

    @Test
    fun edgesClampWithNoGapWhenWiderThanArea() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)
        zoom.pinch(factor = 2f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)

        zoom.pinch(factor = 1f, focusX = 500f, focusY = 500f, dx = 5000f, dy = 5000f)
        val topLeft = checkNotNull(zoom.box)
        assertEquals(0f, topLeft.left, 1e-3f)
        assertEquals(0f, topLeft.top, 1e-3f)

        zoom.pinch(factor = 1f, focusX = 500f, focusY = 500f, dx = -5000f, dy = -5000f)
        val bottomRight = checkNotNull(zoom.box)
        assertEquals(-1000f, bottomRight.left, 1e-3f)
        assertEquals(-1000f, bottomRight.top, 1e-3f)
    }

    @Test
    fun narrowerAxisStaysCentred() {
        val base = fit(1000f, 2000f, 1000, 500)
        zoom.base(base, 1000f, 2000f)

        zoom.pinch(factor = 2f, focusX = 500f, focusY = 1000f, dx = 200f, dy = 300f)
        val box = checkNotNull(zoom.box)
        assertEquals(2000f, box.width, 1e-3f)
        assertEquals(1000f, box.height, 1e-3f)
        assertEquals(-100f, box.left, 1e-3f)
        assertEquals(500f, box.top, 1e-3f)
    }

    @Test
    fun changedAreaOrBoxResetsAndUnchangedKeepsZoom() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)
        zoom.pinch(factor = 3f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)

        zoom.base(fit(1000f, 1000f, 1000, 1000), 1000f, 1000f)
        assertTrue(zoom.zoomed)
        assertEquals(3f, zoom.scale, 1e-4f)

        zoom.base(base, 1200f, 1000f)
        assertFalse(zoom.zoomed)
        assertEquals(1f, zoom.scale, 1e-4f)
        assertSame(base, zoom.box)

        zoom.pinch(factor = 2f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        val wider = fit(1200f, 1000f, 1200, 500)
        zoom.base(wider, 1200f, 1000f)
        assertFalse(zoom.zoomed)
        assertSame(wider, zoom.box)

        zoom.base(null, 1200f, 1000f)
        zoom.pinch(factor = 2f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        assertNull(zoom.box)
        assertFalse(zoom.zoomed)
        assertEquals(1f, zoom.scale, 1e-4f)
    }

    @Test
    fun resetReturnsTheExactBaseBox() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)
        zoom.pinch(factor = 2.5f, focusX = 300f, focusY = 700f, dx = 40f, dy = -20f)
        assertTrue(zoom.zoomed)

        zoom.reset()
        assertFalse(zoom.zoomed)
        assertEquals(1f, zoom.scale, 1e-4f)
        assertSame(base, zoom.box)
    }

    @Test
    fun aTouchOnTheZoomedBoxMapsToTheRightWirePoint() {
        val base = fit(1000f, 1000f, 1000, 1000)
        zoom.base(base, 1000f, 1000f)
        zoom.pinch(factor = 2f, focusX = 500f, focusY = 500f, dx = 0f, dy = 0f)
        val centered = checkNotNull(zoom.box)
        assertEquals(Pair(16383, 16383), centered.toWire(0f, 0f))
        assertEquals(Pair(32767, 32767), centered.toWire(500f, 500f))
        assertEquals(Pair(49151, 49151), centered.toWire(1000f, 1000f))

        zoom.reset()
        zoom.pinch(factor = 2f, focusX = 0f, focusY = 0f, dx = 0f, dy = 0f)
        val corner = checkNotNull(zoom.box)
        assertEquals(Pair(0, 0), corner.toWire(0f, 0f))
        assertEquals(Pair(32767, 32767), corner.toWire(1000f, 1000f))
    }
}
