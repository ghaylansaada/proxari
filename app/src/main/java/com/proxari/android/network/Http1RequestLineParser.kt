package com.proxari.android.network

import com.proxari.android.runtime.proxy.ProxyConnectionHandler
import java.io.InputStream

/**
 * Stateless HTTP/1.x framing helpers for reading a request line, header block, and fixed-length bodies from an
 * [InputStream] (typically a proxied client socket).
 *
 * Used by [ProxyConnectionHandler] to parse inbound proxy traffic without pulling in a full HTTP server stack.
 * Callers must serialize access to a single stream: these functions do not synchronize reads. Different streams may
 * be parsed concurrently.
 */
internal object Http1RequestLineParser {

    /**
     * Reads a single line up to and including a CRLF or bare LF terminator; the terminator is not included in the result.
     *
     * @param input Stream positioned at the first byte of the line.
     * @return Text without line ending; empty string if the stream hits EOF before any byte or before a line ends.
     */
    fun readLine(input: InputStream): String {
        val sb = StringBuilder()
        var prev = -1
        var curr: Int

        while (input.read().also { curr = it } != -1) {
            when {
                prev == '\r'.code && curr == '\n'.code -> {
                    if (sb.isNotEmpty()) sb.deleteCharAt(sb.length - 1)
                    break
                }
                curr == '\n'.code -> break
                else -> sb.append(curr.toChar())
            }
            prev = curr
        }
        return sb.toString()
    }

    /**
     * Reads header fields until an empty line (the blank line that separates headers from the optional body).
     *
     * Names are normalized to lowercase. If the same name appears more than once, the last value wins. Lines without
     * a colon are ignored. Obsolete HTTP/1.x header folding (continuation lines) is not supported.
     *
     * @param input Stream positioned immediately after the request line; first [readLine] must yield the first header
     * or the blank line.
     * @return Insertion-ordered map of header name to value.
     */
    fun readHeaders(input: InputStream): Map<String, String> {
        val headers = LinkedHashMap<String, String>()

        while (true) {
            val line = readLine(input)

            if (line.isEmpty()) break

            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
            }
        }

        return headers
    }

    /**
     * Blocks until [count] bytes are read or EOF is reached.
     *
     * @param input Source stream.
     * @param count Non-negative number of bytes to read.
     * @return A buffer of length [count] if fully satisfied; otherwise a shorter copy containing only bytes read.
     */
    fun readExact(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var off = 0
        var rem = count

        while (rem > 0) {
            val n = input.read(buf, off, rem)

            if (n == -1) break

            off += n
            rem -= n
        }

        return if (off == count) buf else buf.copyOf(off)
    }
}
