package com.nahnil.visualflow

import android.app.Application
import android.content.Context
import com.nahnil.visualflow.core.storage.FileWorkflowRepository
import java.io.File

/** Owns the one workflow repository, shared by the screens and the Accessibility service. */
class VisualFlowApp : Application() {
    val repository: FileWorkflowRepository by lazy {
        FileWorkflowRepository(File(filesDir, "workflows"))
    }
}

val Context.appRepository: FileWorkflowRepository
    get() = (applicationContext as VisualFlowApp).repository
