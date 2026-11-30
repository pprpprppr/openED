package org.opened.app.ui.platform

import androidx.compose.runtime.Composable

@Composable
expect fun rememberPlatformFileExporter(
    onResult: (String) -> Unit
): (PlatformExportFileRequest) -> Unit
