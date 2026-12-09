package com.repai.dataset.armcheck

/** Single HTTP byte ranges used by local video seeking. End is inclusive. */
internal data class CurlVideoRange(val start: Long, val end: Long) {
    val length: Long get() = end - start + 1

    companion object {
        fun parse(header: String?, size: Long): CurlVideoRange? {
            if (size <= 0) return null
            if (header == null) return CurlVideoRange(0, size - 1)
            val match = Regex("bytes=(\\d*)-(\\d*)").matchEntire(header.trim()) ?: return null
            val start = match.groupValues[1]
            val end = match.groupValues[2]
            if (start.isEmpty()) {
                val suffix = end.toLongOrNull()?.takeIf { it > 0 } ?: return null
                return CurlVideoRange((size - suffix).coerceAtLeast(0), size - 1)
            }
            val first = start.toLongOrNull()?.takeIf { it in 0 until size } ?: return null
            val last = if (end.isEmpty()) size - 1 else end.toLongOrNull()?.coerceAtMost(size - 1) ?: return null
            return if (last >= first) CurlVideoRange(first, last) else null
        }
    }
}
