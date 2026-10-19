package dev.phoneagent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.phoneagent.data.ProviderType

fun providerColor(type: ProviderType): Color = when (type) {
    ProviderType.OPENROUTER -> Color(0xFF7C5CFC)
    ProviderType.OPENAI -> Color(0xFF10A37F)
    ProviderType.OPENCODE -> Color(0xFF4D6BFE)
    ProviderType.OPENCODE_GO -> Color(0xFF6D5EF8)
    ProviderType.DEEPSEEK -> Color(0xFF3B6EF6)
    ProviderType.CUSTOM -> Color(0xFF8B95A7)
}

fun providerShortName(type: ProviderType): String = when (type) {
    ProviderType.OPENROUTER -> "OR"
    ProviderType.OPENAI -> "AI"
    ProviderType.OPENCODE -> "OC"
    ProviderType.OPENCODE_GO -> "GO"
    ProviderType.DEEPSEEK -> "DS"
    ProviderType.CUSTOM -> "API"
}

@Composable
fun ProviderAvatar(type: ProviderType, size: Dp = 42.dp) {
    val color = providerColor(type)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            providerShortName(type),
            color = color,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

fun shortModelName(id: String, max: Int = 24): String {
    val clean = id.substringAfterLast('/').ifBlank { id }
    return if (clean.length <= max) clean else clean.take(max - 1) + "…"
}
