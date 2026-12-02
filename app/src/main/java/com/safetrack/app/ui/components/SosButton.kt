package com.safetrack.app.ui.components

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safetrack.app.R
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.ui.theme.SafeTrackRedDark
import com.safetrack.app.ui.theme.SafeTrackRedLight

/**
 * Bouton SOS en relief : socle biseauté, calotte bombée avec reflet, ombre portée,
 * et enfoncement réel au toucher (la calotte descend dans son socle).
 * Il reste rouge quel que soit le thème Material You.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SosButton(
    modifier: Modifier = Modifier,
    onSosTriggered: () -> Unit,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    val description = stringResource(R.string.cd_sos)

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // 0 = relâché (calotte haute), 1 = enfoncé
    val pressDepth by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "sosPress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseHalo"
    )

    val travelPx = with(LocalDensity.current) { 9.dp.toPx() }
    val disabledAlpha = if (enabled) 1f else 0.55f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(248.dp)
            .graphicsLayer { alpha = disabledAlpha }
            .semantics { contentDescription = description }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outer = size.minDimension / 2f
            val bezelRadius = outer * 0.86f
            val capRadius = outer * 0.74f
            val lift = travelPx * (1f - pressDepth)          // hauteur de la calotte au-dessus du socle
            val capCenter = Offset(center.x, center.y - lift + travelPx / 2f)

            // 1. Halo pulsant (appel à l'action), uniquement quand le bouton est actif
            if (enabled) {
                drawCircle(
                    color = SafeTrackRed.copy(alpha = 0.22f * (1f - pulse)),
                    radius = bezelRadius + (outer - bezelRadius) * pulse,
                    center = center
                )
            }

            // 2. Ombre portée au sol, plus diffuse quand la calotte est haute
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.38f), Color.Transparent),
                    center = Offset(center.x, center.y + outer * 0.10f),
                    radius = bezelRadius * 1.12f
                ),
                radius = bezelRadius * 1.12f,
                center = Offset(center.x, center.y + outer * 0.10f)
            )

            // 3. Socle biseauté (anneau métallique éclairé par le haut)
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF2F2F2), Color(0xFFBDBDBD), Color(0xFF6E6E6E)),
                    startY = center.y - bezelRadius,
                    endY = center.y + bezelRadius
                ),
                radius = bezelRadius,
                center = center
            )
            // Creux du socle : dégradé inversé pour donner la profondeur
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF3A0A0A), Color(0xFF5C1010), Color(0xFF7A1A1A)),
                    startY = center.y - bezelRadius,
                    endY = center.y + bezelRadius
                ),
                radius = bezelRadius * 0.93f,
                center = center
            )

            // 4. Flanc de la calotte (épaisseur visible sous la face avant)
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(SafeTrackRedDark, Color(0xFF5A0000)),
                    startY = capCenter.y - capRadius,
                    endY = capCenter.y + capRadius + lift
                ),
                radius = capRadius,
                center = Offset(capCenter.x, capCenter.y + lift)
            )

            // 5. Face avant bombée : dégradé radial décentré vers la source de lumière (haut-gauche)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SafeTrackRedLight, SafeTrackRed, SafeTrackRedDark),
                    center = Offset(capCenter.x - capRadius * 0.28f, capCenter.y - capRadius * 0.38f),
                    radius = capRadius * 1.45f
                ),
                radius = capRadius,
                center = capCenter
            )

            // 6. Liseré lumineux sur l'arête supérieure
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                    startY = capCenter.y - capRadius,
                    endY = capCenter.y + capRadius * 0.2f
                ),
                radius = capRadius - 2.dp.toPx(),
                center = capCenter,
                style = Stroke(width = 3.dp.toPx())
            )

            // 7. Reflet brillant (ovale) sur la moitié haute, atténué à l'enfoncement
            val glossWidth = capRadius * 1.25f
            val glossHeight = capRadius * 0.72f
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f * (1f - 0.5f * pressDepth)),
                        Color.White.copy(alpha = 0.04f)
                    ),
                    startY = capCenter.y - capRadius * 0.92f,
                    endY = capCenter.y - capRadius * 0.92f + glossHeight
                ),
                topLeft = Offset(capCenter.x - glossWidth / 2f, capCenter.y - capRadius * 0.92f),
                size = Size(glossWidth, glossHeight)
            )

            // 8. Ombre interne en bas de la face (accentue le bombé)
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                    startY = capCenter.y + capRadius * 0.25f,
                    endY = capCenter.y + capRadius
                ),
                radius = capRadius,
                center = capCenter
            )
        }

        // Zone tactile + libellé : suivent la calotte quand elle s'enfonce
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize(0.74f)
                .graphicsLayer { translationY = -travelPx * (1f - pressDepth) + travelPx / 2f }
                .clip(CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null, // l'enfoncement 3D remplace l'ondulation
                    role = Role.Button,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            vibrator?.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
                        }
                        onSosTriggered()
                    },
                    onLongClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1))
                        }
                        onSosTriggered()
                    }
                )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.sos_btn),
                    color = Color.White,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.45f),
                            offset = Offset(0f, 5f),
                            blurRadius = 8f
                        )
                    )
                )
            }
        }
    }
}
