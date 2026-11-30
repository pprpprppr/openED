package org.opened.app.ui.platform

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberPlatformFileExporter(
    onResult: (String) -> Unit
): (PlatformExportFileRequest) -> Unit {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    var pendingRequest by remember { mutableStateOf<PlatformExportFileRequest?>(null) }

    fun handleSelectedUri(uri: android.net.Uri?) {
        val req = pendingRequest
        pendingRequest = null
        if (uri == null || req == null) return

        val writeResult = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(req.bytes)
                stream.flush()
            } ?: error("Unable to open output stream for export.")
        }

        writeResult.fold(
            onSuccess = {
                if (req.openAfterSave) {
                    runCatching {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, req.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(viewIntent, "Open ${req.suggestedFileName}"))
                    }
                }
                currentOnResult("Saved ${req.suggestedFileName}")
            },
            onFailure = { error ->
                currentOnResult("Export failed: ${error.localizedMessage ?: "unable to write file"}")
            }
        )
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        handleSelectedUri(uri)
    }

    val htmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        handleSelectedUri(uri)
    }

    val genericLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        handleSelectedUri(uri)
    }

    return remember(context) {
        { request ->
            pendingRequest = request
            when (request.extension.lowercase()) {
                "pdf" -> pdfLauncher.launch(request.suggestedFileName)
                "html", "htm" -> htmlLauncher.launch(request.suggestedFileName)
                else -> genericLauncher.launch(request.suggestedFileName)
            }
        }
    }
}
