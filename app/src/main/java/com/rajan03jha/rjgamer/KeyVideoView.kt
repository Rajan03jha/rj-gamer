package com.rajan03jha.rjgamer

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * लगातार घूमने वाला वीडियो (आवाज़ सिर्फ़ sound = true होने पर)। चाहें तो हरा (green screen) पीछे वाला हिस्सा हटता है,
 * और गोल या गोल कोने वाला आकार मिलता है।
 */
class KeyVideoView(
    context: Context, private val file: File, private val keyGreen: Boolean, private val shape: Int,
    private val sound: Boolean, private val onSize: (Int, Int) -> Unit, private val onError: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {
    private val main = Handler(Looper.getMainLooper())
    private var renderer: Renderer? = null
    private var player: MediaPlayer? = null
    @Volatile private var videoWidth = 1
    @Volatile private var videoHeight = 1

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(out: SurfaceTexture, width: Int, height: Int) {
        renderer = Renderer(out, width, height).also { it.start() }
    }

    override fun onSurfaceTextureSizeChanged(out: SurfaceTexture, width: Int, height: Int) {
        renderer?.resize(width, height)
    }

    override fun onSurfaceTextureDestroyed(out: SurfaceTexture): Boolean {
        stopPlayer()
        renderer?.stop() ?: return true
        renderer = null
        return false // renderer अपना काम खत्म करके खुद छोड़ेगा
    }

    override fun onSurfaceTextureUpdated(out: SurfaceTexture) {}

    private fun stopPlayer() {
        player?.release()
        player = null
    }

    private fun play(input: Surface, from: Renderer) {
        if (renderer !== from) return
        stopPlayer()
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setSurface(input)
                if (!sound) setVolume(0f, 0f)
                isLooping = true
                setOnVideoSizeChangedListener { _, w, h ->
                    if (w > 0 && h > 0) {
                        this@KeyVideoView.videoWidth = w
                        this@KeyVideoView.videoHeight = h
                        onSize(w, h)
                    }
                }
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ -> onError(); true }
                prepareAsync()
            }
        } catch (e: Exception) {
            onError()
        }
    }

    private inner class Renderer(
        private val out: SurfaceTexture, @Volatile private var width: Int, @Volatile private var height: Int,
    ) {
        private val thread = HandlerThread("char-video").apply { start() }
        private val handler = Handler(thread.looper)
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var egl = EGL14.EGL_NO_CONTEXT
        private var surface = EGL14.EGL_NO_SURFACE
        private var input: SurfaceTexture? = null
        private var inputSurface: Surface? = null
        private var program = 0
        private var texture = 0
        private val matrix = FloatArray(16)
        private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

        fun start() = handler.post {
            try {
                setUp()
            } catch (e: Exception) {
                main.post(onError)
            }
        }

        fun resize(w: Int, h: Int) {
            width = w
            height = h
        }

        fun stop() {
            handler.post {
                input?.release()
                inputSurface?.release()
                if (egl != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    EGL14.eglDestroySurface(display, surface)
                    EGL14.eglDestroyContext(display, egl)
                }
                out.release()
                thread.quitSafely()
            }
        }

        private fun setUp() {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1))
            val wanted = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) && count[0] > 0)
            egl = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            surface = EGL14.eglCreateWindowSurface(display, configs[0], out, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, surface, surface, egl))

            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, VERTEX))
            GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
            GLES20.glLinkProgram(program)

            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            texture = ids[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            for (side in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) {
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, side, GLES20.GL_CLAMP_TO_EDGE)
            }
            for (filter in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) {
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, filter, GLES20.GL_LINEAR)
            }
            val source = SurfaceTexture(texture)
            val target = Surface(source)
            input = source
            inputSurface = target
            source.setOnFrameAvailableListener({ draw() }, handler)
            main.post { play(target, this) }
        }

        private fun compile(type: Int, code: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
            return shader
        }

        private fun draw() {
            val source = input ?: return
            runCatching {
                source.updateTexImage()
                source.getTransformMatrix(matrix)
                GLES20.glViewport(0, 0, width, height)
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glUseProgram(program)
                val position = GLES20.glGetAttribLocation(program, "position")
                GLES20.glEnableVertexAttribArray(position)
                GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
                GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "matrix"), 1, false, matrix, 0)
                // डिब्बा भरने के लिए बीच से काटें
                val video = videoWidth.toFloat() / videoHeight
                val box = width.toFloat() / maxOf(1, height)
                GLES20.glUniform2f(
                    GLES20.glGetUniformLocation(program, "crop"),
                    minOf(1f, box / video), minOf(1f, video / box),
                )
                GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "box"), width.toFloat(), height.toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "key"), if (keyGreen) 1f else 0f)
                val radius = when (shape) {
                    1 -> minOf(width, height) / 2f
                    2 -> minOf(width, height) * 0.18f
                    else -> 0f
                }
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "radius"), radius)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                EGL14.eglSwapBuffers(display, surface)
            }
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec2 position;
            uniform mat4 matrix;
            uniform vec2 crop;
            varying vec2 uv;
            varying vec2 spot;
            void main() {
                gl_Position = vec4(position, 0.0, 1.0);
                spot = position * 0.5 + 0.5;
                vec2 cut = (spot - 0.5) * crop + 0.5;
                uv = (matrix * vec4(cut, 0.0, 1.0)).xy;
            }
        """
        const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES picture;
            uniform float key;
            uniform float radius;
            uniform vec2 box;
            varying vec2 uv;
            varying vec2 spot;
            void main() {
                vec3 c = texture2D(picture, uv).rgb;
                float a = 1.0;
                if (key > 0.5) {
                    float other = max(c.r, c.b);
                    a = 1.0 - smoothstep(0.08, 0.25, c.g - other);
                    c.g = min(c.g, other + 0.08);
                }
                if (radius > 0.0) {
                    vec2 q = abs(spot - 0.5) * box - (box * 0.5 - radius);
                    a *= 1.0 - clamp(length(max(q, 0.0)) - radius + 0.5, 0.0, 1.0);
                }
                gl_FragColor = vec4(c * a, a);
            }
        """
    }
}
