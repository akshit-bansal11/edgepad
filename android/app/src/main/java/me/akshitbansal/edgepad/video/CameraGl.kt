package me.akshitbansal.edgepad.video

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val VERTEX =
    "attribute vec4 position; uniform mat4 transform; varying vec2 at;" +
        "void main() { gl_Position = position;" +
        " at = (transform * vec4((position.xy + 1.0) * 0.5, 0.0, 1.0)).xy; }"
private const val FRAGMENT =
    "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float; uniform samplerExternalOES picture; varying vec2 at;" +
        "void main() { gl_FragColor = texture2D(picture, at); }"

private const val MATRIX = 16
private const val CORNERS = 4
private const val FLOAT_BYTES = 4

/** EGL_RECORDABLE_ANDROID: a surface an encoder reads. */
private const val RECORDABLE = 0x3142

/**
 * Draws the camera's newest picture, turned upright, onto the preview and onto the encoder, on the GPU: no picture is
 * ever copied into the app. Made, used and released on one thread.
 *
 * @throws IllegalStateException when the phone's GPU will not do it.
 */
class CameraGl {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: android.opengl.EGLContext
    private val idle: EGLSurface
    private val program: Int
    private var texture = 0
    private var input: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private val camera = FloatArray(MATRIX)
    private val transform = FloatArray(MATRIX)
    private val quad =
        ByteBuffer
            .allocateDirect(CORNERS * 2 * FLOAT_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
                position(0)
            }
    private val size = IntArray(1)

    init {
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)) { "No EGL" }
        val wanted =
            intArrayOf(
                EGL14.EGL_RED_SIZE,
                8,
                EGL14.EGL_GREEN_SIZE,
                8,
                EGL14.EGL_BLUE_SIZE,
                8,
                EGL14.EGL_RENDERABLE_TYPE,
                EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE,
                EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
                RECORDABLE,
                1,
                EGL14.EGL_NONE,
            )
        val found = arrayOfNulls<EGLConfig>(1)
        EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, IntArray(1), 0)
        config = checkNotNull(found[0]) { "No EGL config" }
        val version = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        context = checkNotNull(EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, version, 0))
        val one = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        idle = checkNotNull(EGL14.eglCreatePbufferSurface(display, config, one, 0))
        check(EGL14.eglMakeCurrent(display, idle, idle, context)) { "No EGL context" }
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        check(linked[0] == GLES20.GL_TRUE) { "No shader" }
    }

    /** A surface for the camera to draw into; [onPicture] runs on [handler] for each picture. Ends the last one. */
    fun newInput(
        width: Int,
        height: Int,
        handler: Handler,
        onPicture: () -> Unit,
    ): Surface {
        endInput()
        val name = IntArray(1)
        GLES20.glGenTextures(1, name, 0)
        texture = name[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val source = SurfaceTexture(texture)
        source.setDefaultBufferSize(width, height)
        source.setOnFrameAvailableListener({ onPicture() }, handler)
        input = source
        return Surface(source).also { inputSurface = it }
    }

    /** Takes the newest picture from the camera; false when there is no camera surface to take it from. */
    fun latch(): Boolean {
        val source = input ?: return false
        source.updateTexImage()
        source.getTransformMatrix(camera)
        return true
    }

    /** A drawing surface over [surface], or null when it is already gone. */
    fun window(surface: Surface): EGLSurface? {
        if (!surface.isValid) return null
        val made = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        return made?.takeIf { it != EGL14.EGL_NO_SURFACE }
    }

    /**
     * The latched picture onto [target], turned [turn] degrees and, for the front camera, flipped so that it reads as
     * others see it. [width] by [height] is the upright picture, fitted whole into the surface.
     */
    fun draw(
        target: EGLSurface,
        turn: Int,
        front: Boolean,
        width: Int,
        height: Int,
    ) {
        if (!EGL14.eglMakeCurrent(display, target, target, context)) return
        EGL14.eglQuerySurface(display, target, EGL14.EGL_WIDTH, size, 0)
        val wide = size[0]
        EGL14.eglQuerySurface(display, target, EGL14.EGL_HEIGHT, size, 0)
        val high = size[0]
        val scale = minOf(wide.toFloat() / width, high.toFloat() / height)
        val across = (width * scale).toInt()
        val down = (height * scale).toInt()
        GLES20.glViewport(0, 0, wide, high)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glViewport((wide - across) / 2, (high - down) / 2, across, down)

        // Applied to a corner from the bottom up: turned back, flipped, then the camera's own transform.
        camera.copyInto(transform)
        Matrix.translateM(transform, 0, HALF, HALF, 0f)
        if (front) Matrix.scaleM(transform, 0, -1f, 1f, 1f)
        Matrix.rotateM(transform, 0, -turn.toFloat(), 0f, 0f, 1f)
        Matrix.translateM(transform, 0, -HALF, -HALF, 0f)

        GLES20.glUseProgram(program)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        val position = GLES20.glGetAttribLocation(program, "position")
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "transform"), 1, false, transform, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, CORNERS)
        EGLExt.eglPresentationTimeANDROID(display, target, input?.timestamp ?: 0L)
        EGL14.eglSwapBuffers(display, target)
    }

    fun endWindow(target: EGLSurface) {
        EGL14.eglMakeCurrent(display, idle, idle, context)
        EGL14.eglDestroySurface(display, target)
    }

    fun release() {
        endInput()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, idle)
        EGL14.eglDestroyContext(display, context)
    }

    private fun endInput() {
        inputSurface?.release()
        inputSurface = null
        input?.release()
        input = null
        if (texture != 0) GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
        texture = 0
    }

    private fun shader(
        type: Int,
        source: String,
    ): Int {
        val made = GLES20.glCreateShader(type)
        GLES20.glShaderSource(made, source)
        GLES20.glCompileShader(made)
        return made
    }

    private companion object {
        const val HALF = 0.5f
    }
}
