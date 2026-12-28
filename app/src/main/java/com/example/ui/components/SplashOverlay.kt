package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.PearlWhite
import com.example.ui.theme.RoyalIndigoDeep
import com.example.ui.theme.SilverMist
import com.example.ui.theme.VelvetAbyss
import kotlinx.coroutines.delay

@Composable
fun BrandedSplashOverlay(
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(true) }
    val emblemScale = remember { Animatable(0.86f) }

    LaunchedEffect(Unit) {
        emblemScale.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing)
        )
        delay(550)
        visible = false
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 380)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            RoyalIndigoDeep,
                            MidnightVelvet,
                            VelvetAbyss
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = VelvetAbyss,
                    border = BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                GoldShimmer,
                                ChampagneGold,
                                AuroraTeal
                            )
                        )
                    ),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .size(124.dp)
                        .scale(emblemScale.value)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_future_vision_fg_1797250366746),
                        contentDescription = "Future Vision AI Manager Emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(28.dp))
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "FUTURE VISION",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldShimmer,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "AI Manager",
                    style = MaterialTheme.typography.displaySmall,
                    color = PearlWhite
                )

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    BurnishedGold,
                                    GoldShimmer,
                                    AuroraTeal
                                )
                            )
                        )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Ephemeral Notices • Permanent Telegram",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverMist
                )
            }
        }
    }
}
