package com.example.motobot // Убедись, что пакет твой

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Модель частицы для дождя и снега
private data class WeatherParticle(
    var x: Float,
    var y: Float,
    val speed: Float,
    val size: Float,
    val alpha: Float,
    val driftOffset: Float = 0f,
    var rotation: Float = 0f,
    val rotationSpeed: Float = 0f
)

// НОВАЯ МОДЕЛЬ ДЛЯ ОБЛАКА
private data class CloudConfig(
    val initialXRatio: Float, // Начальное положение по X (0.0 - 1.0)
    val yRatio: Float,        // Положение по Y (высота), чем больше - тем ниже
    val speedFactor: Float,   // Множитель скорости
    val scale: Float,         // Масштаб размера
    val alpha: Float          // Прозрачность
)

@Composable
fun WeatherLayer(weatherState: WeatherState) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (weatherState) {
            WeatherState.RAIN -> AibiRainAnimationTexture()
            WeatherState.SNOW -> AibiSnowAnimationTexture()
            WeatherState.SUN -> AibiSunAnimation()
            WeatherState.CLOUDY -> AibiCloudyAnimationTexture()
            WeatherState.NONE -> {}
        }
    }
}
// --- ОБНОВЛЕННАЯ АНИМАЦИЯ ОБЛАКОВ (НАД ГЛАЗАМИ) ---
@Composable
private fun AibiCloudyAnimationTexture() {
    val cloudImage = ImageBitmap.imageResource(id = R.drawable.ic_cloud)

    // Подняли облака выше (yRatio от -0.05 до 0.2) и чуть уменьшили масштаб
    val clouds = remember {
        listOf(
            // 1. Самое низкое, слегка касается верхнего края глаз
            CloudConfig(initialXRatio = 0.0f, yRatio = 0.20f, speedFactor = 0.9f, scale = 0.65f, alpha = 0.85f),
            // 2. Высоко, на заднем плане
            CloudConfig(initialXRatio = 0.4f, yRatio = 0.05f, speedFactor = 0.6f, scale = 0.45f, alpha = 0.5f),
            // 3. Среднее по высоте
            CloudConfig(initialXRatio = 0.7f, yRatio = 0.12f, speedFactor = 0.75f, scale = 0.5f, alpha = 0.7f),
            // 4. Самое высокое и медленное (у самого верхнего края экрана)
            CloudConfig(initialXRatio = 0.2f, yRatio = -0.05f, speedFactor = 0.4f, scale = 0.35f, alpha = 0.4f),
            // 5. Еще одно среднее, плывет чуть ниже
            CloudConfig(initialXRatio = 0.85f, yRatio = 0.18f, speedFactor = 0.8f, scale = 0.55f, alpha = 0.6f)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cloud_ticker")
    val moveXMaster by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 5000f,
        animationSpec = infiniteRepeatable(tween(80000, easing = LinearEasing)),
        label = "cloud_move_master"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseCloudWidth = w * 0.8f

        clouds.forEach { cloud ->
            val currentCloudWidth = baseCloudWidth * cloud.scale
            val currentCloudHeight = currentCloudWidth * 0.55f // Соотношение сторон картинки

            // Вычисляем позицию X
            val loopDistance = w + currentCloudWidth + w * 0.2f
            val startX = w * cloud.initialXRatio
            val currentX = (startX + moveXMaster * cloud.speedFactor) % loopDistance - currentCloudWidth

            drawImage(
                image = cloudImage,
                dstOffset = IntOffset(
                    x = currentX.toInt(),
                    y = (h * cloud.yRatio).toInt() // Теперь они высоко!
                ),
                dstSize = IntSize(currentCloudWidth.toInt(), currentCloudHeight.toInt()),
                alpha = cloud.alpha
            )
        }
    }
}

// --- ДОЖДЬ С ТЕКСТУРОЙ ---
@Composable
private fun AibiRainAnimationTexture() {
    val rainDropImage = ImageBitmap.imageResource(id = R.drawable.ic_rain_drop)

    val particles = remember {
        List(50) {
            WeatherParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat(-1f, 0f),
                speed = Random.nextFloat(15f, 40f),
                size = Random.nextFloat(50f, 120f),
                alpha = Random.nextFloat(0.3f, 0.7f)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "rain_ticker")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "tick"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val dropWidth = 12.dp.toPx()

        particles.forEach { p ->
            p.y += p.speed
            if (p.y > h) {
                p.y = -p.size
                p.x = Random.nextFloat()
            }

            drawImage(
                image = rainDropImage,
                dstOffset = IntOffset(x = (p.x * w).toInt(), y = p.y.toInt()),
                dstSize = IntSize(width = dropWidth.toInt(), height = p.size.toInt()),
                alpha = p.alpha
            )
        }
        time.let { }
    }
}

// --- СНЕГ С ТЕКСТУРОЙ СНЕЖИНКИ ---
@Composable
private fun AibiSnowAnimationTexture() {
    val snowflakeImage = ImageBitmap.imageResource(id = R.drawable.ic_snowflake)

    val particles = remember {
        List(40) {
            WeatherParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat(-1f, 1f) * 1000f,
                speed = Random.nextFloat(1f, 3f),
                size = Random.nextFloat(15f, 30f),
                alpha = Random.nextFloat(0.5f, 0.9f),
                driftOffset = Random.nextFloat(0f, 2 * PI.toFloat()),
                rotation = Random.nextFloat(0f, 360f),
                rotationSpeed = Random.nextFloat(-2f, 2f)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "snow_ticker")
    val frameCounter by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing)),
        label = "frame_ticker"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        particles.forEach { p ->
            p.y += p.speed
            p.rotation += p.rotationSpeed
            val drift = sin(frameCounter * 0.5f + p.driftOffset) * 2f

            if (p.y > h + p.size) {
                p.y = -p.size
                p.x = Random.nextFloat()
            }

            val centerX = (p.x * w) + drift
            val centerY = p.y
            val imgSizePx = p.size.dp.toPx()

            rotate(degrees = p.rotation, pivot = Offset(centerX, centerY)) {
                drawImage(
                    image = snowflakeImage,
                    dstOffset = IntOffset(
                        x = (centerX - imgSizePx / 2).toInt(),
                        y = (centerY - imgSizePx / 2).toInt()
                    ),
                    dstSize = IntSize(imgSizePx.toInt(), imgSizePx.toInt()),
                    alpha = p.alpha
                )
            }
        }
    }
}

// --- СОЛНЦЕ ---
@Composable
private fun AibiSunAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "sun_anim")

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(80000, easing = LinearEasing)),
        label = "sun_rotation"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sun_pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val sunCenter = Offset(w, 0f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFE082).copy(alpha = 0.6f), Color.Transparent),
                center = sunCenter,
                radius = w * 1.5f
            ),
            center = sunCenter,
            radius = w * 1.5f
        )

        rotate(degrees = rotation, pivot = sunCenter) {
            for (i in 0 until 14) {
                rotate(degrees = (i * (360f / 14f)), pivot = sunCenter) {
                    val rayPath = Path().apply {
                        moveTo(sunCenter.x, sunCenter.y)
                        lineTo(sunCenter.x - 30.dp.toPx(), sunCenter.y + w * 2.5f)
                        lineTo(sunCenter.x + 30.dp.toPx(), sunCenter.y + w * 2.5f)
                        close()
                    }
                    drawPath(
                        path = rayPath,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFF9C4).copy(alpha = 0.25f), Color.Transparent),
                            start = sunCenter,
                            end = Offset(sunCenter.x, sunCenter.y + w * 1.5f)
                        )
                    )
                }
            }
        }

        val flareColors = listOf(
            Color(0xFFFFF59D).copy(alpha = 0.2f * pulse),
            Color(0xFFFFFFFF).copy(alpha = 0.15f * pulse),
            Color(0xFFFFE082).copy(alpha = 0.25f * pulse),
            Color(0xFFFFFFFF).copy(alpha = 0.1f * pulse)
        )
        drawCircle(color = flareColors[0], radius = w * 0.15f, center = Offset(w * 0.75f, h * 0.2f))
        drawCircle(color = flareColors[1], radius = w * 0.25f, center = Offset(w * 0.45f, h * 0.5f))
        drawCircle(color = flareColors[2], radius = w * 0.1f, center = Offset(w * 0.3f, h * 0.7f))
        drawCircle(color = flareColors[3], radius = w * 0.35f, center = Offset(w * 0.1f, h * 0.9f))
    }
}

// Вспомогательная функция для генерации случайных Float в заданном диапазоне
fun Random.nextFloat(from: Float, until: Float): Float {
    return from + this.nextFloat() * (until - from)
}