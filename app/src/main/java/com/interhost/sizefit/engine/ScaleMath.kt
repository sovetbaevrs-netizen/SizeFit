package com.interhost.sizefit.engine

import kotlin.math.sqrt

internal object ScaleMath {
    fun next(width: Int, height: Int, encodedBytes: Long, targetBytes: Long): Pair<Int, Int> {
        require(width > 0 && height > 0 && encodedBytes > 0 && targetBytes > 0)
        val ratio = sqrt(targetBytes.toDouble() / encodedBytes).coerceIn(0.25, 0.85)
        return (width * ratio).toInt().coerceAtLeast(1) to (height * ratio).toInt().coerceAtLeast(1)
    }
}
