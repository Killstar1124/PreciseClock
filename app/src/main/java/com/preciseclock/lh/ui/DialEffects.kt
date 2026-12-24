package com.preciseclock.lh.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 极光粒子背景。粒子推进由外部统一帧循环调用 [ParticleField.advanceTo]，
 * 时间源也由调用方传入（[timeSec]），与表盘共用同一时钟，不另起 System.nanoTime 抖动。
 */
@Composable
fun AuroraParticles(
    modifier: Modifier = Modifier,
    colors: List<Color>,
    field: ParticleField,
    pulse: () -> Float = { 0f },
    timeSec: () -> Float = { 0f },
) {
    // pulse/timeSec 在 Canvas 绘制 lambda 内读取，连续动画只触发重绘、不触发组合重组
    Canvas(modifier) {
        val pulseValue = pulse()
        val time = timeSec()
        val w = size.width
        val h = size.height
        val glow = 0.25f + 0.35f * pulseValue
        for (p in field.particles) {
            val swayX = sin(time * 0.6f + p.phase) * p.sway
            val px = (p.x + swayX) * w
            val py = p.y * h
            val c = colors.getOrElse(p.colorIndex) { Color.White }
            // 粒子半径按屏幕短边缩放（以 360dp 手机为基准），平板/折叠屏上不会显得过小
            val scale = (minOf(w, h) / 360f).coerceIn(0.75f, 2.2f)
            val r = p.radius * scale
            drawCircle(c.copy(alpha = 0.10f * glow), radius = r * 3.2f, center = Offset(px, py))
            drawCircle(c.copy(alpha = 0.55f * glow), radius = r, center = Offset(px, py))
        }
    }
}

/** 粒子状态与推进：归一化坐标，按毫秒增量上移，飘出顶部从底部重生。 */
class ParticleField(count: Int, colorCount: Int) {
    internal val particles: List<Particle> = List(count) {
        Particle(
            x = Random.nextFloat(),
            y = Random.nextFloat(),
            speed = 0.02f + Random.nextFloat() * 0.05f,
            radius = 1.2f + Random.nextFloat() * 2.6f,
            colorIndex = Random.nextInt(colorCount),
            phase = Random.nextFloat() * 2f * PI.toFloat(),
            sway = 0.02f + Random.nextFloat() * 0.05f,
        )
    }
    private var lastNanos = 0L

    fun advanceTo(nowNanos: Long) {
        if (lastNanos == 0L) {
            lastNanos = nowNanos
            return
        }
        val dtSec = ((nowNanos - lastNanos).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
        lastNanos = nowNanos
        for (p in particles) {
            p.y -= p.speed * dtSec
            if (p.y < -0.05f) {
                p.y = 1.05f
                p.x = Random.nextFloat()
            }
        }
    }
}

data class Particle(
    var x: Float,
    var y: Float,
    val speed: Float,
    val radius: Float,
    val colorIndex: Int,
    val phase: Float,
    val sway: Float,
)

/**
 * 读取加速度传感器，返回归一化倾斜 [-1,1] 的 x/y。
 * 开关判断在内部（DisposableEffect 里注册/注销），调用方无条件调用，避免组合树结构变化。
 * 无传感器或关闭时返回 (0,0)，采样率用 SENSOR_DELAY_GAME 降低开销。
 */
@Composable
fun rememberTilt(enabled: Boolean): Pair<Float, Float> {
    val ctx = LocalContext.current
    var tilt by remember { mutableStateOf(0f to 0f) }
    DisposableEffect(ctx, enabled) {
        if (enabled) {
            val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var smoothX = 0f
            var smoothY = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val g = 9.81f
                    val rawX = (e.values[0] / g).coerceIn(-1f, 1f)
                    val rawY = (e.values[1] / g).coerceIn(-1f, 1f)
                    smoothX += (rawX - smoothX) * 0.12f
                    smoothY += (rawY - smoothY) * 0.12f
                    tilt = smoothX to smoothY
                }
                override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
            }
            if (sm != null && sensor != null) {
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }
            onDispose {
                sm?.unregisterListener(listener)
                tilt = 0f to 0f
            }
        } else {
            tilt = 0f to 0f
            onDispose {}
        }
    }
    return tilt
}
