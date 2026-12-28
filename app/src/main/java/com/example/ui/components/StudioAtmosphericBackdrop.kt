package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.LuminousBorder
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.RoyalIndigoDeep
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.VelvetAbyss

/**
 * Full-bleed atmospheric backdrop featuring a deep midnight velvet canvas,
 * subtle Champagne Gold & Aurora Teal radial light blooms, and a delicate
 * architectural dot texture so every screen feels layered and executive.
 */
@Composable
fun StudioAtmosphericBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Deep base diagonal gradient
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        RoyalIndigoDeep,
                        MidnightVelvet,
                        VelvetAbyss
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )

            // Warm Champagne Gold ambient glow (top-right)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ChampagneGold.copy(alpha = 0.16f),
                        ChampagneGold.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.92f, h * 0.06f),
                    radius = w * 0.85f
                ),
                center = Offset(w * 0.92f, h * 0.06f),
                radius = w * 0.85f
            )

            // Cool Aurora Teal ambient glow (mid-left)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AuroraTeal.copy(alpha = 0.13f),
                        AuroraTeal.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.04f, h * 0.42f),
                    radius = w * 0.78f
                ),
                center = Offset(w * 0.04f, h * 0.42f),
                radius = w * 0.78f
            )

            // Deep Royal Sapphire glow (bottom-right)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF4F46E5).copy(alpha = 0.15f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.85f, h * 0.88f),
                    radius = w * 0.80f
                ),
                center = Offset(w * 0.85f, h * 0.88f),
                radius = w * 0.80f
            )

            // Ultra-subtle architectural diagonal hairlines
            val step = 52.dp.toPx()
            val dotRadius = 1.dp.toPx()
            val dotColor = Color.White.copy(alpha = 0.04f)
            var y = step * 0.5f
            while (y < h) {
                var x = step * 0.5f
                while (x < w) {
                    drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        content()
    }
}

/**
 * Shared luminous hairline border for premium dark glass cards.
 */
fun premiumGlassBorder(accentGold: Boolean = false): BorderStroke = BorderStroke(
    width = 1.dp,
    brush = Brush.linearGradient(
        colors = if (accentGold) {
            listOf(
                ChampagneGold.copy(alpha = 0.55f),
                SoftGoldBorder.copy(alpha = 0.35f),
                LuminousBorder.copy(alpha = 0.30f)
            )
        } else {
            listOf(
                LuminousBorder.copy(alpha = 0.65f),
                LuminousBorder.copy(alpha = 0.25f)
            )
        }
    )
)
