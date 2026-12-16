/*
 * Portions of this file are derived from the AOSP "Fall" live wallpaper:
 *   packages/wallpapers/Basic/src/com/android/wallpaper/fall/fall.rs
 *   packages/wallpapers/Basic/src/com/android/wallpaper/fall/FallRS.java
 *
 * Copyright (C) 2009 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modified for OpenGL ES 3.0 / Kotlin by Isyarname, 2026.
 */

package com.isyarname.waterwallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.random.Random

class WaterRenderer(private val context: Context) {

    private val LEAVES_COUNT = 14
    private val LEAVES_TEXTURES_COUNT = 8
    private val LEAF_SIZE = 0.55f

    // ---- water
    private var program = 0
    private var texturePond = 0
    private var vertexBuffer: FloatBuffer? = null
    private var indexBuffer: ShortBuffer? = null
    private var indexCount = 0
    private var uMeshSizeLoc = 0
    private var uTexScaleLoc = 0
    private var uTextureLoc = 0
    private var uXOffsetLoc = 0
    private var uDropLocs = IntArray(10)

    // ---- leaves
    private var leafProgram = 0
    private var textureLeaves = 0
    private var leafKeyWhite = 0f

    private var leafQuadBuffer: FloatBuffer? = null
    private var leafInstanceBuffer: FloatBuffer? = null
    private val leafInstanceData = FloatArray(LEAVES_COUNT * 10)

    private var leafUGlWidthLoc = 0
    private var leafUGlHeightLoc = 0
    private var leafUTextureLoc = 0
    private var leafUKeyWhiteLoc = 0
    private var leafUTintLoc = 0
    private var leafUIsShadowLoc = 0
    private var leafUXOffsetLoc = 0
    private var leafUTexScaleXLoc = 0

    private var xOffset = 0f
    private var currentTexScaleX = 1f
    private var currentDropSpeed = 0f

    // ---- drops
    private data class Drop(
        var ampS: Float = 0f, var ampE: Float = 0f,
        var spread: Float = 1f, var x: Float = 0f, var y: Float = 0f
    )
    private val drops = Array(10) { Drop() }

    // ---- leaf state
    private class Leaf {
        var x = 0f; var y = 0f
        var scale = 0.45f; var angle = 0f; var spin = 0f
        var sprite = 0
        var altitude = -1f
        var rippled = 1f
        var deltaX = 0f; var deltaY = -0.04f
        var newLeaf = 0
    }
    private val leaves = Array(LEAVES_COUNT) { Leaf() }

    private var lastTime = 0L
    private var startTime = 0L
    private var dt = 0.05f

    private var meshWidth = 0
    private var meshHeight = 0
    private var screenWidth = 0
    private var screenHeight = 0
    private var texAspect = 1f

    private var glWidth = 2f
    private var glHeight = 2f

    private val rnd = Random(System.nanoTime())

    // ---------------------------------------------------------------- lifecycle

    fun onSurfaceCreated() {
        GLES30.glClearColor(0f, 0f, 0f, 1f)

        program = ShaderUtils.loadProgram(
            context, "shaders/water_vertex.glsl", "shaders/simple_fragment.glsl"
        )
        uMeshSizeLoc = GLES30.glGetUniformLocation(program, "uMeshSize")
        uTexScaleLoc = GLES30.glGetUniformLocation(program, "uTexScale")
        uTextureLoc = GLES30.glGetUniformLocation(program, "uTexture")
        uXOffsetLoc = GLES30.glGetUniformLocation(program, "uXOffset")
        for (i in 0 until 10) {
            uDropLocs[i] = GLES30.glGetUniformLocation(
                program, "uDrop${String.format("%02d", i + 1)}"
            )
        }

        leafProgram = ShaderUtils.loadProgram(
            context, "shaders/leaf_vertex.glsl", "shaders/leaf_fragment.glsl"
        )
        leafUGlWidthLoc = GLES30.glGetUniformLocation(leafProgram, "uGlWidth")
        leafUGlHeightLoc = GLES30.glGetUniformLocation(leafProgram, "uGlHeight")
        leafUTextureLoc = GLES30.glGetUniformLocation(leafProgram, "uLeafTexture")
        leafUKeyWhiteLoc = GLES30.glGetUniformLocation(leafProgram, "uKeyWhite")
        leafUTintLoc = GLES30.glGetUniformLocation(leafProgram, "uTint")
        leafUIsShadowLoc = GLES30.glGetUniformLocation(leafProgram, "uIsShadow")
        leafUXOffsetLoc = GLES30.glGetUniformLocation(leafProgram, "uXOffset")
        leafUTexScaleXLoc = GLES30.glGetUniformLocation(leafProgram, "uTexScaleX")

        val opts = BitmapFactory.Options().apply { inScaled = false }
        val probe = BitmapFactory.decodeResource(context.resources, R.drawable.pond, opts)
        if (probe != null) {
            if (probe.height > 0) texAspect = probe.width.toFloat() / probe.height
            probe.recycle()
        }

        texturePond = loadTexture(R.drawable.pond)
        val (tex, white) = loadLeavesTexture(R.drawable.leaves)
        textureLeaves = tex
        leafKeyWhite = if (white) 1f else 0f

        createLeafQuad()
        leafInstanceBuffer = ByteBuffer.allocateDirect(LEAVES_COUNT * 10 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()

        initLeaves()
        lastTime = System.currentTimeMillis()
        startTime = System.nanoTime()
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        screenWidth = width
        screenHeight = height
        GLES30.glViewport(0, 0, width, height)
        if (height >= width) {
            glWidth = 2f
            glHeight = 2f * height / width
        } else {
            glHeight = 2f
            glWidth = 2f * width / height
        }
        createMesh(width, height)
        initLeaves()
    }

    fun setXOffset(offset: Float) {
        xOffset = offset
    }

    // ---------------------------------------------------------------- draw

    fun drawFrame() {
        if (meshWidth == 0 || meshHeight == 0) return

        val now = System.currentTimeMillis()
        dt = (now - lastTime) * 0.001f
        if (dt > 0.2f) dt = 0.2f
        lastTime = now

        checkAmbientRipple()
        for (d in drops) {
            d.spread += 30f * dt
            d.ampE = if (d.spread > 0f) d.ampS / d.spread else 0f
        }
        updateLeaves(dt)
        reorderLeaves()
        buildLeafInstanceData()

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val scrAspect = if (screenHeight > 0) screenWidth.toFloat() / screenHeight else 1f

        // 1. Water
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texturePond)
        GLES30.glUniform1i(uTextureLoc, 0)

        val uvScaleX: Float
        val uvScaleY: Float
        if (texAspect > scrAspect) {
            uvScaleX = scrAspect / texAspect
            uvScaleY = 1f
        } else {
            uvScaleX = 1f
            uvScaleY = texAspect / scrAspect
        }

        currentTexScaleX = uvScaleX
        currentDropSpeed = if (uvScaleX > 0.001f) (1f - uvScaleX) / uvScaleX else 0f

        GLES30.glUniform2f(uMeshSizeLoc, (meshWidth - 1).toFloat(), (meshHeight - 1).toFloat())
        GLES30.glUniform2f(uTexScaleLoc, uvScaleX, uvScaleY)
        GLES30.glUniform1f(uXOffsetLoc, xOffset)

        for (i in 0 until 10) {
            val d = drops[i]
            GLES30.glUniform4f(uDropLocs[i], d.x, d.y, d.ampE * 5.0f, d.spread)
        }

        GLES30.glEnableVertexAttribArray(0)
        vertexBuffer?.let { vb ->
            vb.position(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, vb)
            indexBuffer?.let { ib ->
                ib.position(0)
                GLES30.glDrawElements(
                    GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, ib
                )
            }
        }
        GLES30.glDisableVertexAttribArray(0)

        // 2. Leaves
        drawLeaves()
    }

    private fun drawLeaves() {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(leafProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureLeaves)
        GLES30.glUniform1i(leafUTextureLoc, 0)
        GLES30.glUniform1f(leafUKeyWhiteLoc, leafKeyWhite)
        GLES30.glUniform1f(leafUGlWidthLoc, glWidth)
        GLES30.glUniform1f(leafUGlHeightLoc, glHeight)
        GLES30.glUniform1f(leafUXOffsetLoc, xOffset)
        GLES30.glUniform1f(leafUTexScaleXLoc, currentTexScaleX)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glEnableVertexAttribArray(3)

        leafQuadBuffer?.let {
            it.position(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, it)
        }
        leafInstanceBuffer?.let {
            it.position(0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 40, it)
            it.position(4)
            GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 40, it)
            it.position(8)
            GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, 40, it)
        }
        GLES30.glVertexAttribDivisor(1, 1)
        GLES30.glVertexAttribDivisor(2, 1)
        GLES30.glVertexAttribDivisor(3, 1)

        // Shadow pass (stays at base position, black, alpha 0.15)
        GLES30.glUniform1f(leafUIsShadowLoc, 1f)
        GLES30.glUniform4f(leafUTintLoc, 0f, 0f, 0f, 0.15f)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, LEAVES_COUNT)

        // Leaf pass
        GLES30.glUniform1f(leafUIsShadowLoc, 0f)
        GLES30.glUniform4f(leafUTintLoc, 1f, 1f, 1f, 1f)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, LEAVES_COUNT)

        GLES30.glVertexAttribDivisor(1, 0)
        GLES30.glVertexAttribDivisor(2, 0)
        GLES30.glVertexAttribDivisor(3, 0)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glDisableVertexAttribArray(3)

        GLES30.glDisable(GLES30.GL_BLEND)
    }

    // ---------------------------------------------------------------- leaves

    private fun initLeaves() {
        for (leaf in leaves) {
            val sprite = rnd.nextInt(LEAVES_TEXTURES_COUNT)
            leaf.x = randRange(-glWidth, glWidth)
            leaf.y = randRange(-glHeight * 0.5f, glHeight * 0.5f)
            leaf.scale = randRange(0.4f, 0.5f)
            leaf.angle = randRange(0f, 360f)
            leaf.spin = Math.toDegrees(randRange(-0.02f, 0.02f).toDouble()).toFloat() * 0.25f * 20f
            leaf.sprite = sprite
            leaf.altitude = -1f
            leaf.rippled = 1f
            leaf.deltaX = randRange(-0.01f, 0.01f)
            leaf.deltaY = -randRange(0.036f, 0.044f)
            leaf.newLeaf = 0
        }
    }

    private fun respawnLeaf(leaf: Leaf) {
        val sprite = rnd.nextInt(LEAVES_TEXTURES_COUNT)
        leaf.x = randRange(-glWidth, glWidth)
        leaf.y = randRange(-glHeight * 0.5f, glHeight * 0.5f)
        leaf.scale = randRange(0.4f, 0.5f)
        leaf.spin = Math.toDegrees(randRange(-0.02f, 0.02f).toDouble()).toFloat() * 0.35f * 20f
        leaf.sprite = sprite
        leaf.altitude = 0.7f
        leaf.rippled = -1f
        leaf.deltaX = randRange(-0.01f, 0.01f)
        leaf.deltaY = -randRange(0.036f, 0.044f)
        leaf.newLeaf = 1
    }

    private fun updateLeaves(dt: Float) {
        for (leaf in leaves) {
            if (leaf.altitude <= 0f) {
                if (leaf.rippled < 0f) {
                    genLeafDrop(leaf, 1.5f)
                    leaf.spin *= 0.25f
                    leaf.rippled = 1f
                }
                leaf.x += leaf.deltaX * dt
                leaf.y += leaf.deltaY * dt
                leaf.angle += leaf.spin * dt
            } else {
                leaf.altitude -= 0.15f * dt
                leaf.angle += leaf.spin * 2f * dt
            }

            val s = leaf.scale
            if (-LEAF_SIZE * s + leaf.x > glWidth ||
                LEAF_SIZE * s + leaf.x < -glWidth ||
                LEAF_SIZE * s + leaf.y < -glHeight * 0.5f
            ) {
                respawnLeaf(leaf)
            }
        }
    }

    private fun reorderLeaves() {
        var hasNew = false
        for (leaf in leaves) if (leaf.newLeaf != 0) { hasNew = true; break }
        if (!hasNew) return

        val old = ArrayList<Leaf>(LEAVES_COUNT)
        val fresh = ArrayList<Leaf>(LEAVES_COUNT)
        for (leaf in leaves) {
            if (leaf.newLeaf == 0) old.add(leaf) else fresh.add(leaf)
        }
        for (l in fresh) l.newLeaf = 0

        var idx = 0
        for (l in old) leaves[idx++] = l
        for (l in fresh) leaves[idx++] = l
    }

    private fun buildLeafInstanceData() {
        for (i in 0 until LEAVES_COUNT) {
            val leaf = leaves[i]
            val base = i * 10
            leafInstanceData[base + 0] = leaf.x
            leafInstanceData[base + 1] = leaf.y
            leafInstanceData[base + 2] = leaf.scale
            leafInstanceData[base + 3] = leaf.angle
            leafInstanceData[base + 4] = leaf.sprite.toFloat() / LEAVES_TEXTURES_COUNT
            leafInstanceData[base + 5] = (leaf.sprite + 1).toFloat() / LEAVES_TEXTURES_COUNT

            val fade = if (leaf.altitude > 0f) {
                if (leaf.altitude >= 0.4f) {
                    (1f - (leaf.altitude - 0.4f) / 0.1f).coerceIn(0f, 1f)
                } else 1f
            } else 1f

            leafInstanceData[base + 6] = fade
            leafInstanceData[base + 7] = if (leaf.altitude > 0f) fade else 0f
            leafInstanceData[base + 8] = if (leaf.altitude > 0f) leaf.altitude else 0f
            leafInstanceData[base + 9] = 0f
        }
        leafInstanceBuffer?.let {
            it.position(0)
            it.put(leafInstanceData)
            it.position(0)
        }
    }

    // ---------------------------------------------------------------- drops

    private fun checkAmbientRipple() {
        var add = false
        for (d in drops) {
            if (d.ampE < 0.005f) { add = true; break }
        }
        if (add) {
            val i = rnd.nextInt(LEAVES_COUNT)
            genLeafDrop(leaves[i], 0.1f + rnd.nextFloat() * 0.3f)
        }
    }

    private fun genLeafDrop(leaf: Leaf, amp: Float) {
        // Leaf is displayed at:
        //   screenUV = (leaf.x + glWidth/2)/glWidth + 0.5*dropSpeed - xOffset*dropSpeed
        // Water shader computes dropPos = (screenUV + xOffset*dropSpeed) * cells,
        // so the stored drop coordinate must be:
        //   meshX = ((leaf.x + glWidth/2)/glWidth + 0.5*dropSpeed) * cells
        val nx = (leaf.x + glWidth * 0.5f) / glWidth + 0.5f * currentDropSpeed
        val ny = (leaf.y + glHeight * 0.5f) / glHeight
        val cellsX = (meshWidth - 1).toFloat()
        val cellsY = (meshHeight - 1).toFloat()
        dropMeshBottomUp(nx * cellsX, ny * cellsY, amp)
    }

    fun addDrop(x: Float, y: Float) {
        if (screenWidth == 0 || screenHeight == 0) return
        val cellsX = (meshWidth - 1).toFloat()
        val cellsY = (meshHeight - 1).toFloat()
        // Water shader: dropPos = (screenUV + xOffset*dropSpeed) * cells
        val nx = x / screenWidth + xOffset * currentDropSpeed
        val ny = 1f - y / screenHeight
        dropMeshBottomUp(nx * cellsX, ny * cellsY, 2.0f)
    }

    private fun dropMeshBottomUp(meshX: Float, meshYBottomUp: Float, ampS: Float) {
        var iMin = 0
        var minAmp = 10000f
        for (ct in 0 until 10) {
            if (drops[ct].ampE < minAmp) {
                iMin = ct
                minAmp = drops[ct].ampE
            }
        }
        drops[iMin].ampS = ampS
        drops[iMin].spread = 0f
        drops[iMin].x = meshX
        drops[iMin].y = meshYBottomUp
        drops[iMin].spread += 30f * dt
        drops[iMin].ampE = if (drops[iMin].spread > 0f) ampS / drops[iMin].spread else 0f
    }

    // ---------------------------------------------------------------- geometry

    private fun createLeafQuad() {
        val quad = floatArrayOf(
            -0.5f, -0.5f,
            0.5f, -0.5f,
            -0.5f,  0.5f,
            0.5f,  0.5f
        )
        val bb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder())
        leafQuadBuffer = bb.asFloatBuffer().apply { put(quad); position(0) }
    }

    private fun createMesh(width: Int, height: Int) {
        val wResolution = 48 + 2
        val hResolution = ((height * 48) / width) + 2

        meshWidth = wResolution + 1
        meshHeight = hResolution + 1

        val vertices = ArrayList<Float>(meshWidth * meshHeight * 2)
        val indices = ArrayList<Short>(wResolution * hResolution * 6)

        for (y in 0..hResolution) {
            val yOffset = (y.toFloat() / hResolution) * 2.0f - 1.0f
            for (x in 0..wResolution) {
                vertices.add((x.toFloat() / wResolution) * 2.0f - 1.0f)
                vertices.add(yOffset)
            }
        }

        for (y in 0 until hResolution) {
            val shift = (y and 1) == 0
            for (x in 0 until wResolution) {
                val index = (y * (wResolution + 1) + x).toShort()
                val iWR1 = (index + wResolution + 1).toShort()

                if (shift) {
                    indices.add(index)
                    indices.add((index + 1).toShort())
                    indices.add(iWR1)
                    indices.add((index + 1).toShort())
                    indices.add((iWR1 + 1).toShort())
                    indices.add(iWR1)
                } else {
                    indices.add(index)
                    indices.add(iWR1)
                    indices.add((iWR1 + 1).toShort())
                    indices.add(index)
                    indices.add((index + 1).toShort())
                    indices.add((iWR1 + 1).toShort())
                }
            }
        }

        val floatArray = vertices.toFloatArray()
        val bbVertices = ByteBuffer.allocateDirect(floatArray.size * 4)
        bbVertices.order(ByteOrder.nativeOrder())
        vertexBuffer = bbVertices.asFloatBuffer()
        vertexBuffer?.put(floatArray)
        vertexBuffer?.position(0)

        val shortArray = indices.toShortArray()
        val bbIndices = ByteBuffer.allocateDirect(shortArray.size * 2)
        bbIndices.order(ByteOrder.nativeOrder())
        indexBuffer = bbIndices.asShortBuffer()
        indexBuffer?.put(shortArray)
        indexBuffer?.position(0)

        indexCount = shortArray.size
    }

    // ---------------------------------------------------------------- textures

    private fun loadTexture(resId: Int): Int {
        val options = BitmapFactory.Options().apply { inScaled = false }
        val bitmap = BitmapFactory.decodeResource(context.resources, resId, options)
        return uploadTexture(bitmap)
    }

    private fun loadLeavesTexture(resId: Int): Pair<Int, Boolean> {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeResource(context.resources, resId, options)
        val cornerAlpha = (bitmap.getPixel(0, 0) ushr 24) and 0xFF
        val whiteBackground = cornerAlpha == 255
        val tex = uploadTexture(bitmap)
        return tex to whiteBackground
    }

    private fun uploadTexture(bitmap: Bitmap): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[0])
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)

        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        bitmap.recycle()
        return textures[0]
    }

    private fun randRange(min: Float, max: Float): Float =
        min + rnd.nextFloat() * (max - min)
}