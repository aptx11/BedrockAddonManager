package com.bedrock.addonsmanager.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import com.bedrock.addonsmanager.ui.theme.BackgroundAnimation
import com.bedrock.addonsmanager.ui.theme.LocalBackgroundAnimation
import com.bedrock.addonsmanager.ui.theme.LocalParallaxEnabled
import com.bedrock.addonsmanager.ui.theme.LocalRandomAnimationCadence
import com.bedrock.addonsmanager.ui.theme.RandomAnimationCadence
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val ANIMATABLE_STYLES = listOf(
    BackgroundAnimation.CIRCLES,
    BackgroundAnimation.RINGS,
    BackgroundAnimation.MESH,
    BackgroundAnimation.SPACE,
    BackgroundAnimation.SHAPES,
    BackgroundAnimation.SNOW,
    BackgroundAnimation.GRID,
    BackgroundAnimation.PARTICLES,
    BackgroundAnimation.LAVA_LAMP
)

/**
 * Lightweight Compose Canvas animated background inspired by Morphe.
 * Renders subtle theme-tinted geometry behind app screens with optional
 * accelerometer parallax shifting.
 */
@Composable
fun AnimatedAppBackground(
    modifier: Modifier = Modifier
) {
    val selected = LocalBackgroundAnimation.current
    val cadence = LocalRandomAnimationCadence.current
    val parallaxEnabled = LocalParallaxEnabled.current
    val scheme = MaterialTheme.colorScheme

    val resolvedAnimation = remember(selected, cadence) {
        if (selected != BackgroundAnimation.RANDOM) {
            selected
        } else {
            val seed = when (cadence) {
                RandomAnimationCadence.ON_LAUNCH -> System.currentTimeMillis()
                RandomAnimationCadence.DAILY -> {
                    val cal = Calendar.getInstance()
                    (cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)).toLong()
                }
                RandomAnimationCadence.EVERY_3_DAYS -> {
                    val cal = Calendar.getInstance()
                    (cal.get(Calendar.YEAR) * 1000 + (cal.get(Calendar.DAY_OF_YEAR) / 3)).toLong()
                }
            }
            val index = Random(seed).nextInt(ANIMATABLE_STYLES.size)
            ANIMATABLE_STYLES[index]
        }
    }

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    DisposableEffect(parallaxEnabled, resolvedAnimation) {
        if (!parallaxEnabled || resolvedAnimation == BackgroundAnimation.NONE) {
            tiltX = 0f
            tiltY = 0f
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val targetX = (-event.values[0] / 9.8f).coerceIn(-1f, 1f)
                val targetY = ((event.values[1] - 4.5f) / 9.8f).coerceIn(-1f, 1f)
                tiltX += (targetX - tiltX) * 0.08f
                tiltY += (targetY - tiltY) * 0.08f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
    ) {
        if (resolvedAnimation == BackgroundAnimation.NONE) return@Box

        val transition = rememberInfiniteTransition(label = "bgAnim")
        val progress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bgProgress"
        )

        val primaryColor = scheme.primary
        val secondaryColor = scheme.tertiary
        val lineColor = scheme.outlineVariant

        val seeds = remember(resolvedAnimation) {
            val rng = Random(42 + resolvedAnimation.ordinal)
            List(28) {
                Quad(
                    rng.nextFloat(),
                    rng.nextFloat(),
                    0.35f + rng.nextFloat() * 0.9f,
                    rng.nextFloat() * 6.28318f
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val px = tiltX * 26f
            val py = tiltY * 26f
            val angle = progress * 2f * PI.toFloat()

            when (resolvedAnimation) {
                BackgroundAnimation.NONE, BackgroundAnimation.RANDOM -> Unit

                BackgroundAnimation.CIRCLES -> {
                    seeds.take(10).forEachIndexed { idx, s ->
                        val color = if (idx % 2 == 0) primaryColor else secondaryColor
                        val cx = s.x * w + sin(angle + s.phase) * 30f + px * s.scale
                        val cy = s.y * h + cos(angle + s.phase) * 34f + py * s.scale
                        val r = (45f + idx * 14f) * s.scale
                        drawCircle(
                            color = color.copy(alpha = 0.06f),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
                }

                BackgroundAnimation.RINGS -> {
                    val center = Offset(w * 0.5f + px * 1.4f, h * 0.42f + py * 1.4f)
                    val maxR = maxOf(w, h) * 0.75f
                    for (i in 0 until 7) {
                        val t = (progress + i / 7f) % 1f
                        val r = t * maxR
                        val alpha = (1f - t) * 0.14f
                        drawCircle(
                            color = primaryColor.copy(alpha = alpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 2.2f)
                        )
                    }
                }

                BackgroundAnimation.MESH -> {
                    val points = seeds.take(16).map { s ->
                        Offset(
                            s.x * w + sin(angle + s.phase) * 42f + px * s.scale,
                            s.y * h + cos(angle * 0.9f + s.phase) * 48f + py * s.scale
                        )
                    }
                    val maxDist = minOf(w, h) * 0.52f
                    for (i in points.indices) {
                        for (j in i + 1 until points.size) {
                            val d = (points[i] - points[j]).getDistance()
                            if (d < maxDist) {
                                val alpha = (1f - d / maxDist) * 0.18f
                                drawLine(
                                    color = lineColor.copy(alpha = alpha),
                                    start = points[i],
                                    end = points[j],
                                    strokeWidth = 1.4f
                                )
                            }
                        }
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.16f),
                            radius = 3.2f,
                            center = points[i]
                        )
                    }
                }

                BackgroundAnimation.SPACE -> {
                    seeds.forEachIndexed { idx, s ->
                        val sx = (s.x * w + px * s.scale) % w
                        val sy = ((s.y + progress * 0.25f * s.scale) % 1f) * h + py * s.scale
                        val twinkle = (sin(angle * 2f + s.phase) * 0.5f + 0.5f)
                        val alpha = 0.08f + twinkle * 0.22f
                        drawCircle(
                            color = (if (idx % 4 == 0) primaryColor else Color.White).copy(alpha = alpha),
                            radius = 1.5f + s.scale * 2.2f,
                            center = Offset(sx, sy)
                        )
                    }
                }

                BackgroundAnimation.SHAPES -> {
                    seeds.take(12).forEachIndexed { idx, s ->
                        val cx = s.x * w + sin(angle + s.phase) * 28f + px * s.scale
                        val cy = ((s.y + progress * 0.15f) % 1f) * h + py * s.scale
                        val r = 24f * s.scale + (idx % 3) * 14f
                        val rot = (progress * 360f + idx * 40f) % 360f
                        val sides = 3 + (idx % 3)
                        rotate(degrees = rot, pivot = Offset(cx, cy)) {
                            val path = Path()
                            for (k in 0 until sides) {
                                val a = (k * 2.0 * PI / sides).toFloat()
                                val vx = cx + cos(a) * r
                                val vy = cy + sin(a) * r
                                if (k == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
                            }
                            path.close()
                            drawPath(
                                path = path,
                                color = (if (idx % 2 == 0) primaryColor else secondaryColor).copy(alpha = 0.09f),
                                style = Stroke(width = 1.8f)
                            )
                        }
                    }
                }

                BackgroundAnimation.SNOW -> {
                    seeds.forEach { s ->
                        val cx = s.x * w + sin(angle * 1.5f + s.phase) * 22f + px * s.scale
                        val cy = ((s.y + progress * (0.4f + s.scale * 0.5f)) % 1f) * h + py * s.scale
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.08f + s.scale * 0.09f),
                            radius = 2f + s.scale * 3.5f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                BackgroundAnimation.GRID -> {
                    val step = 64f
                    val offsetX = (progress * step + px) % step
                    val offsetY = (progress * step + py) % step
                    var x = -step + offsetX
                    while (x < w + step) {
                        drawLine(
                            color = lineColor.copy(alpha = 0.14f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1f
                        )
                        x += step
                    }
                    var y = -step + offsetY
                    while (y < h + step) {
                        drawLine(
                            color = lineColor.copy(alpha = 0.14f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                        y += step
                    }
                }

                BackgroundAnimation.PARTICLES -> {
                    seeds.forEachIndexed { idx, s ->
                        val cx = s.x * w + cos(angle + s.phase) * 55f + px * s.scale
                        val cy = s.y * h + sin(angle * 1.2f + s.phase) * 60f + py * s.scale
                        val color = if (idx % 2 == 0) primaryColor else secondaryColor
                        drawCircle(
                            color = color.copy(alpha = 0.14f),
                            radius = 3.5f * s.scale + 2f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                BackgroundAnimation.LAVA_LAMP -> {
                    seeds.take(5).forEachIndexed { idx, s ->
                        val cx = s.x * w + sin(angle + s.phase) * (w * 0.14f) + px * 1.6f
                        val cy = s.y * h + cos(angle * 0.8f + s.phase) * (h * 0.12f) + py * 1.6f
                        val r = minOf(w, h) * (0.28f + (idx % 3) * 0.08f)
                        val color = if (idx % 2 == 0) primaryColor else secondaryColor
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(color.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

private data class Quad(val x: Float, val y: Float, val scale: Float, val phase: Float)
