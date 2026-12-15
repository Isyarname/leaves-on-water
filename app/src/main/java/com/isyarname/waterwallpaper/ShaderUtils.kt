package com.isyarname.waterwallpaper

import android.content.Context
import android.opengl.GLES30
import java.io.BufferedReader
import java.io.InputStreamReader

object ShaderUtils {
    fun loadShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            throw RuntimeException("Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    fun loadProgram(context: Context, vertexPath: String, fragmentPath: String): Int {
        val vSource = loadAssetString(context, vertexPath)
        val fSource = loadAssetString(context, fragmentPath)

        val vertexShader = loadShader(GLES30.GL_VERTEX_SHADER, vSource)
        val fragmentShader = loadShader(GLES30.GL_FRAGMENT_SHADER, fSource)

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val linked = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            throw RuntimeException("Program link error: ${GLES30.glGetProgramInfoLog(program)}")
        }

        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        return program
    }

    private fun loadAssetString(context: Context, path: String): String {
        val inputStream = context.assets.open(path)
        val reader = BufferedReader(InputStreamReader(inputStream))
        return reader.use { it.readText() }
    }
}