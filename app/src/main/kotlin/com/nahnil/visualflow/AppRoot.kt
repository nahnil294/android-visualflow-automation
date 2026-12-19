package com.nahnil.visualflow

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nahnil.visualflow.core.editor.WorkflowIds

private sealed interface Screen {
    data object Home : Screen
    data class Editor(val workflowId: String, val isNew: Boolean) : Screen
    data object Tools : Screen
}

/** Minimal navigation: one screen at a time, Back returns to the home screen. */
@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    when (val current = screen) {
        Screen.Home -> HomeScreen(
            onNew = { screen = Screen.Editor(WorkflowIds.generate(), isNew = true) },
            onEdit = { id -> screen = Screen.Editor(id, isNew = false) },
            onTools = { screen = Screen.Tools },
        )

        is Screen.Editor -> RuleEditorScreen(
            workflowId = current.workflowId,
            isNew = current.isNew,
            onClose = { screen = Screen.Home },
        )

        Screen.Tools -> Column(modifier = Modifier.fillMaxSize()) {
            TextButton(onClick = { screen = Screen.Home }) { Text("← Quay lại") }
            SpikeScreen()
        }
    }
}
