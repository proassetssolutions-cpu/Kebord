package com.smartstudy.keyboard.core

/**
 * Pure logic for gradual (chunked) text input.
 * Splits text into ordered chunks preserving every character, space and line break.
 */
object GradualInput {

    /** Split [text] into chunks of [chunkSize] characters (by code points). */
    fun chunk(text: String, chunkSize: Int): List<String> {
        require(chunkSize > 0) { "chunkSize must be > 0" }
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val len = text.length
        var start = 0
        while (start < len) {
            var end = start
            var count = 0
            while (count < chunkSize && end < len) {
                end += Character.charCount(Character.codePointAt(text, end))
                count++
            }
            out.add(text.substring(start, end))
            start = end
        }
        return out
    }

    /** Validate that joining the chunks reproduces the text exactly. */
    fun isLossless(text: String, chunks: List<String>): Boolean = chunks.joinToString("") == text
}

/** Mutable state machine for a gradual-input session (pause / resume / stop). */
class GradualInputSession(
    val text: String,
    val chunkSize: Int,
    val delayMs: Long
) {
    enum class State { RUNNING, PAUSED, FINISHED, STOPPED }

    private val chunks: List<String> = GradualInput.chunk(text, chunkSize)
    var index = 0
        private set
    var state: State = State.RUNNING
        private set

    val totalChunks: Int get() = chunks.size
    val isDone: Boolean get() = state == State.FINISHED || state == State.STOPPED

    /** Returns the next chunk to commit, or null when paused/stopped/finished. */
    fun next(): String? {
        if (state != State.RUNNING) return null
        if (index >= chunks.size) {
            state = State.FINISHED
            return null
        }
        val c = chunks[index++]
        if (index >= chunks.size) state = State.FINISHED
        return c
    }

    fun pause() { if (state == State.RUNNING) state = State.PAUSED }
    fun resume() { if (state == State.PAUSED) state = State.RUNNING }
    fun stop() { state = State.STOPPED }

    fun progress(): Float = if (chunks.isEmpty()) 1f else index.toFloat() / chunks.size
}
