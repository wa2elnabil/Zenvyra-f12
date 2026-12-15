package com.zenvyra.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Host state for app-wide themed messages (replaces system Toast). */
val LocalAppSnackbar = compositionLocalOf<SnackbarHostState?> { null }

/**
 * Material snackbar styled from the active color scheme instead of inverseSurface
 * (which reads as a hard white bar on dark / AMOLED / themed UIs).
 */
@Composable
fun ThemedSnackbarHost(
    hostState: SnackbarHostState,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val action = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    SnackbarHost(hostState = hostState, modifier = modifier) { data: SnackbarData ->
        Snackbar(
            snackbarData = data,
            containerColor = container,
            contentColor = content,
            actionContentColor = action,
            dismissActionContentColor = content,
            shape = RoundedCornerShape(14.dp),
            actionOnNewLine = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
