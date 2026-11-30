package org.opened.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.SwingUtilities

@Composable
actual fun rememberPlatformFileExporter(
    onResult: (String) -> Unit
): (PlatformExportFileRequest) -> Unit {
    val platformOverride = LocalPlatformFileExporter.current
    val currentOnResult by rememberUpdatedState(onResult)

    return remember(platformOverride) {
        { request ->
            if (platformOverride != null) {
                platformOverride(request) { message -> currentOnResult(message) }
            } else {
                SwingUtilities.invokeLater {
                    val dialog = FileDialog(null as Frame?, "Save ${request.suggestedFileName}", FileDialog.SAVE).apply {
                        file = request.suggestedFileName
                        isVisible = true
                    }
                    val chosenName = dialog.file
                    val chosenDir = dialog.directory
                    if (chosenName != null && chosenDir != null) {
                        val finalName = if (chosenName.endsWith(".${request.extension}", ignoreCase = true)) {
                            chosenName
                        } else {
                            "$chosenName.${request.extension}"
                        }
                        val target = File(chosenDir, finalName)
                        runCatching {
                            target.writeBytes(request.bytes)
                            if (request.openAfterSave && Desktop.isDesktopSupported()) {
                                runCatching { Desktop.getDesktop().open(target) }
                            }
                        }.fold(
                            onSuccess = { currentOnResult("Exported ${target.name}") },
                            onFailure = { err ->
                                currentOnResult("Export failed: ${err.localizedMessage ?: "I/O error"}")
                            }
                        )
                    }
                }
            }
        }
    }
}
