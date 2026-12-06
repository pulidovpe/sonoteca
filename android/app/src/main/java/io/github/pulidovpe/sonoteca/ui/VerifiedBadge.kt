package io.github.pulidovpe.sonoteca.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Verde de «completo». No está en el tema del escritorio, así que vive aparte y no toca `NeonPalette` (que vigila `NeonParityTest`). */
object Verified {
    val green = Color(0xFF3DDC84)
}

/** Marca verde de «todo descargado»: un círculo verde con una ✓ oscura. Se pone en artistas, álbumes y listas completos. */
@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Verified.green)
            .semantics { contentDescription = "Completo: todo descargado" },
        contentAlignment = Alignment.Center,
    ) {
        PathIcon(ViewIcons.CHECK, size = size * 0.7f, tint = Neon.textOnAccent)
    }
}
