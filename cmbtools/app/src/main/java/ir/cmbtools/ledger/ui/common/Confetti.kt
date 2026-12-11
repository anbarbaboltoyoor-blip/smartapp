package ir.cmbtools.ledger.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.translate
import ir.cmbtools.ledger.ui.theme.AccentAmber
import ir.cmbtools.ledger.ui.theme.Cream
import ir.cmbtools.ledger.ui.theme.PrimaryBrand
import kotlin.math.sin
import kotlin.random.Random

private const val CONFETTI_DURATION_MS = 1_650
private const val CONFETTI_PIECES = 42

/** یک ذرهٔ کاغذ رنگی — پارامترهای پرواز در فضای Canvas */
@Stable
private class ConfettiPiece(
    val startX: Float,
    val drift: Float,
    val delayFraction: Float,
    val durationFraction: Float,
    val size: Size,
    val color: Color,
    val spin: Float,
    val wave: Float
)

/**
 * جشن موفقیت: بارش ذرات رنگی (زمردی/کهربایی/کرمی) روی کل صفحه
 * برای ~۱٫۶ ثانیه. غیرتعاملی است (لمس‌ها را نمی‌گیرد).
 */
@Composable
fun ConfettiOverlay(modifier: Modifier = Modifier) {
    val pieces = remember {
        val rnd = Random(2026)
        val palette = listOf(PrimaryBrand, AccentAmber, Cream, Color(0xFF10B981), Color(0xFFFFFFFF))
        List(CONFETTI_PIECES) {
            ConfettiPiece(
                startX = rnd.nextFloat(),
                drift = (rnd.nextFloat() * 2f - 1f) * 90f,
                delayFraction = rnd.nextFloat() * 0.45f,
                durationFraction = 0.55f + rnd.nextFloat() * 0.45f,
                size = Size(
                    width = 7f + rnd.nextFloat() * 7f,
                    height = 10f + rnd.nextFloat() * 8f
                ),
                color = palette[rnd.nextInt(palette.size)],
                spin = (rnd.nextFloat() * 2f - 1f) * 720f,
                wave = (rnd.nextFloat() * 2f - 1f) * 34f
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(CONFETTI_DURATION_MS, easing = LinearEasing)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val travel = h + 60f
        pieces.forEach { p ->
            val local = (progress.value - p.delayFraction) / p.durationFraction
            if (local <= 0f || local >= 1f) return@forEach
            val eased = FastOutSlowInEasing.transform(local.toFloat().coerceIn(0f, 1f))
            val y = eased * travel - 30f
            val x = p.startX * w + p.drift * eased + sin((eased * 3f + p.startX) * Math.PI).toFloat() * p.wave
            val alpha = when {
                local < 0.12f -> (local / 0.12f).toFloat()
                local > 0.82f -> (1f - (local - 0.82f) / 0.18f).toFloat()
                else -> 1f
            }.coerceIn(0f, 1f)
            rotate(degrees = p.spin * eased, pivot = Offset(x, y)) {
                translate(left = x - p.size.width / 2f, top = y - p.size.height / 2f) {
                    drawRect(
                        color = p.color.copy(alpha = alpha),
                        topLeft = Offset.Zero,
                        size = p.size
                    )
                }
            }
        }
    }
}
