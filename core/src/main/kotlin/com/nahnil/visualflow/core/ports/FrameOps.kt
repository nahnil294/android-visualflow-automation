package com.nahnil.visualflow.core.ports

/** Copies a rectangle out of a frame (pixel coordinates). Throws if it does not fit. */
fun Frame.crop(x: Int, y: Int, cropWidth: Int, cropHeight: Int): Frame {
    require(cropWidth > 0 && cropHeight > 0) { "Crop size must be positive" }
    require(x >= 0 && y >= 0 && x + cropWidth <= width && y + cropHeight <= height) {
        "Crop ($x,$y ${cropWidth}x$cropHeight) does not fit in ${width}x$height"
    }
    val out = IntArray(cropWidth * cropHeight)
    for (row in 0 until cropHeight) {
        val start = (y + row) * width + x
        argb.copyInto(out, row * cropWidth, start, start + cropWidth)
    }
    return Frame(cropWidth, cropHeight, out)
}
