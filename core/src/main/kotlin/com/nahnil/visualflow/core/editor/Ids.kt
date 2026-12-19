package com.nahnil.visualflow.core.editor

import java.util.UUID

/** First unused reference-image id: img1, img2, ... (always a safe file name). */
fun nextTemplateId(existing: Set<String>): String {
    var n = 1
    while ("img$n" in existing) n++
    return "img$n"
}

object WorkflowIds {
    /** A new random workflow id; hex only, so it is always a safe folder name. */
    fun generate(): String = UUID.randomUUID().toString().replace("-", "").take(12)
}
