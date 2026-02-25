package com.example.motobot // Убедись, что пакет твой

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

enum class BotState {
    IDLE, LISTENING, THINKING, SPEAKING, HAPPY, SAD, DIZZY, LOVE
}
@Composable
fun BotScreen(
    state: BotState,
    weatherState: WeatherState,
    text: String,
    isShaking: Boolean,
    faceOffsetX: Float, // <--- НОВОЕ
    faceOffsetY: Float, // <--- НОВОЕ
    onClick: () -> Unit,
    onDoubleTap: () -> Unit,
    onPet: () -> Unit,
    onSettingsClick: () -> Unit
) {
    // --- 1. РЕЖИМ ФОКУСИРОВКИ ---
    // Бот находится в диалоге, когда он слушает нас или отвечает
    val isDialogActive = state == BotState.LISTENING || state == BotState.SPEAKING

    // Плавное затухание фона (1f = видно полностью, 0f = полностью прозрачно / черный экран)
    val backgroundAlpha by animateFloatAsState(
        targetValue = if (isDialogActive) 0f else 1f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "bg_alpha"
    )

    // Главный контейнер всего экрана
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black) // Базовый цвет экрана - черный
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },          // Одинарный тап
                    onDoubleTap = { onDoubleTap() },// Двойной тап (слушать)
                )
            }
                // 2. БЛОК ПОГЛАЖИВАНИЯ (Скольжение пальцем)
            .pointerInput(Unit) {
                var dragDistance = 0f // Переменная для хранения длины поглаживания

                detectDragGestures(
                    onDragStart = { dragDistance = 0f }, // Обнуляем при касании
                    onDragEnd = {
                        // Если провели пальцем больше 100 пикселей — считаем это поглаживанием!
                        if (dragDistance > 100f) {
                            onPet()
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume() // Поглощаем жест, чтобы экран не пытался скроллиться
                        // Прибавляем длину текущего сдвига
                        dragDistance += dragAmount.getDistance()
                    }
                )
            }
    ) {
        // --- 2. СЛОЙ ПОГОДЫ (Теперь он исчезает при разговоре) ---
        if (backgroundAlpha > 0f) {
            Box(modifier = Modifier.alpha(backgroundAlpha)) {
                WeatherLayer(weatherState = weatherState)
            }
        }

        // --- 3. ИНТЕРФЕЙС ПОВЕРХ ФОНА (Глаза и текст) ---
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Контейнер для глаз
            Row(
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(120.dp)
            ) {
                AibiEye(state = state, weatherState = weatherState, isLeft = true, isShaking = isShaking, faceOffsetX = faceOffsetX, faceOffsetY = faceOffsetY)
                AibiEye(state = state, weatherState = weatherState, isLeft = false, isShaking = isShaking, faceOffsetX = faceOffsetX, faceOffsetY = faceOffsetY)
            }

            Spacer(modifier = Modifier.height(60.dp))

            Text(
                text = text,
                color = if (state == BotState.LOVE) Color(0xFFFF66B2) else Color.Cyan,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // СЛОЙ 2: Анимация погоды
        WeatherLayer(weatherState = weatherState)

        // СЛОЙ 3: Иконка настроек
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Настройки",
                tint = Color.Cyan.copy(alpha = 0.6f),
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

// Параметры форм глаза
private enum class EyeShape(val width: Dp, val height: Dp, val radius: Dp) {
    NORMAL(50.dp, 80.dp, 40.dp),
    WIDE(60.dp, 95.dp, 45.dp),
    SQUINT(55.dp, 30.dp, 15.dp),
    FLAT(55.dp, 8.dp, 4.dp),
    // Для погоды используем форму, похожую на NORMAL, но чуть шире, веко нарисуем поверх
    LIDDED_BASE(60.dp, 80.dp, 40.dp)
}
@Composable
fun AibiEye(state: BotState, weatherState: WeatherState, isLeft: Boolean, isShaking: Boolean, faceOffsetX: Float, faceOffsetY: Float) {
    var isBlinking by remember { mutableStateOf(false) }

    // --- 1. СИСТЕМА ПРИОРИТЕТОВ (ИЗОЛЯЦИЯ АНИМАЦИЙ) ---
    // Бот "занят", если он активно взаимодействует с тобой
    val isBusy = state == BotState.LISTENING || state == BotState.SPEAKING ||
            state == BotState.HAPPY || state == BotState.LOVE || state == BotState.DIZZY

    // Погода влияет на глаза ТОЛЬКО если бот свободен (IDLE или SAD от непогоды)
    val applyWeather = !isBusy

    // Теперь, если бот isBusy, все погодные модификаторы мгновенно отключаются
    val isBadWeather = (weatherState == WeatherState.RAIN || weatherState == WeatherState.SNOW) && applyWeather
    val isSnowing = weatherState == WeatherState.SNOW && applyWeather
    val isSunny = weatherState == WeatherState.SUN && applyWeather
    val isCloudy = weatherState == WeatherState.CLOUDY && applyWeather

    val eyeColor = if (state == BotState.LOVE) Color(0xFFFF66B2) else Color.Cyan

    LaunchedEffect(state) {
        if (state == BotState.IDLE || state == BotState.LISTENING) {
            while (true) {
                delay(Random.nextLong(2000, 5000))
                isBlinking = true
                delay(120)
                isBlinking = false
            }
        }
    }

    // --- 2. ПАРАМЕТРЫ ЛАМПЫ ---
    val targetWidth = when {
        state == BotState.DIZZY -> 75.dp // Расширяем до идеального круга
        state == BotState.LISTENING -> 65.dp
        else -> 55.dp
    }

    val targetHeight = when {
        state == BotState.DIZZY -> 75.dp // Сжимаем до идеального круга
        isSunny || state == BotState.HAPPY || state == BotState.LOVE -> if (isBlinking) 10.dp else 35.dp
        isBlinking && !isCloudy && !isBadWeather -> 10.dp
        else -> 85.dp
    }
    val targetRadius = 40.dp

    val infiniteTransition = rememberInfiniteTransition(label = "eye_effects")
    val sighOffset by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 0.12f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sigh"
    )

    // --- 3. ПАРАМЕТРЫ ВЕК ---
    val targetTopLid = when {
        isBlinking && isCloudy -> 0.65f
        isBlinking && isBadWeather -> 0.95f
        isBadWeather -> 0.45f - sighOffset
        else -> 0f
    }

    val targetBottomLid = when {
        isCloudy -> 0.35f
        else -> 0f
    }

    val targetTopTilt = when {
        isBadWeather -> if (isLeft) -15f else 15f
        else -> 0f
    }

    // --- 4. УМНАЯ СКОРОСТЬ АНИМАЦИИ ---
    val animDuration = when {
        isBlinking -> 80
        // Если бот DIZZY, используем медленную скорость для плавного возврата
        state == BotState.DIZZY -> 350
        isBusy -> 150 // Для остальных резких состояний (слушает, говорит) - быстро
        else -> 350
    }

    val animSpec = tween<Float>(durationMillis = animDuration, easing = FastOutSlowInEasing)
    val animHeightSpec = tween<Dp>(durationMillis = animDuration, easing = FastOutSlowInEasing)

    val animWidth by animateDpAsState(targetWidth, tween(if (isBusy) 150 else 300), label = "w")
    val animHeight by animateDpAsState(targetHeight, animHeightSpec, label = "h")
    val topLid by animateFloatAsState(targetTopLid, animSpec, label = "topLid")
    val bottomLid by animateFloatAsState(targetBottomLid, animSpec, label = "botLid")
    val topTilt by animateFloatAsState(targetTopTilt, animSpec, label = "topTilt")

    val speakPulse by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = if (state == BotState.SPEAKING) 1.05f else 1f,
        animationSpec = infiniteRepeatable(tween(200), RepeatMode.Reverse), label = "pulse"
    )
    val shiverX by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = if (isSnowing && !isBlinking) 2f else 0f,
        animationSpec = infiniteRepeatable(tween(50), RepeatMode.Reverse), label = "shiver"
    )
    val cloudTrackingX by infiniteTransition.animateFloat(
        initialValue = -12f, targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cloud_tracking"
    )
    val lookOffsetX = if (isCloudy && !isBlinking) cloudTrackingX else 0f
    val lookOffsetY = if (isCloudy && !isBlinking) -15f else 0f

    val rawShakeOffset by infiniteTransition.animateFloat(
        initialValue = -45f, targetValue = 45f,
        animationSpec = infiniteRepeatable(tween(70, easing = LinearEasing), RepeatMode.Reverse),
        label = "raw_shake"
    )
    val shakeAmplitude by animateFloatAsState(
        targetValue = if (isShaking) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = LinearOutSlowInEasing),
        label = "shake_amplitude"
    )
    val currentShakeX = rawShakeOffset * shakeAmplitude

    val smoothFaceX by animateFloatAsState(targetValue = faceOffsetX, animationSpec = tween(200, easing = LinearOutSlowInEasing), label = "faceX")
    val smoothFaceY by animateFloatAsState(targetValue = faceOffsetY, animationSpec = tween(200, easing = LinearOutSlowInEasing), label = "faceY")

    Box(
        modifier = Modifier
            .size(100.dp, 120.dp)
            .offset(
                x = (shiverX + lookOffsetX + currentShakeX + smoothFaceX).dp, // Прибавили X
                y = (lookOffsetY + smoothFaceY).dp // Прибавили Y
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().scale(speakPulse)) {
            if (state == BotState.SAD && !isBadWeather) { drawSadArc(eyeColor); return@Canvas }

            // 1. Рисуем "резиновую" неоновую лампу (теперь она сплющивается сама!)
            drawNeonEyeBulb(eyeColor, animWidth.toPx(), animHeight.toPx(), targetRadius.toPx())

            // 2. Накладываем веки-шторки
            drawTopEyelid(animHeight.toPx(), topLid, topTilt)
            drawBottomEyelid(animHeight.toPx(), bottomLid)
        }
    }
}

fun DrawScope.drawTopEyelid(eyeHeight: Float, closureRatio: Float, tiltDegrees: Float) {
    if (closureRatio <= 0f) return

    val eyeTopY = center.y - eyeHeight / 2
    val lidEdgeY = eyeTopY + (eyeHeight * closureRatio)

    rotate(degrees = tiltDegrees, pivot = Offset(center.x, lidEdgeY)) {
        drawRect(
            color = Color.Black,
            // ОГРАНИЧИЛИ ШИРИНУ: Теперь прямоугольник закрывает только этот глаз
            // Выходит за края ровно на половину расстояния между глазами (на 20dp)
            topLeft = Offset(center.x - size.width * 0.7f, -size.height),
            size = Size(size.width * 1.4f, size.height + lidEdgeY)
        )
    }
}

fun DrawScope.drawBottomEyelid(eyeHeight: Float, closureRatio: Float) {
    if (closureRatio <= 0f) return

    val eyeBottomY = center.y + eyeHeight / 2
    val lidEdgeY = eyeBottomY - (eyeHeight * closureRatio)

    drawRect(
        color = Color.Black,
        // Тоже ограничили ширину для нижнего века
        topLeft = Offset(center.x - size.width * 0.7f, lidEdgeY),
        size = Size(size.width * 1.4f, size.height * 2)
    )
}

fun DrawScope.drawNeonEyeBulb(color: Color, width: Float, height: Float, radius: Float) {
    val center = Offset(size.width / 2, size.height / 2)
    val topLeftX = center.x - width / 2
    val topLeftY = center.y - height / 2

    // 1. Создаем эффект "Bloom" (Свечение вокруг лампы)
    for (i in 3 downTo 1) {
        val spread = i * 6.dp.toPx() // Разлет свечения
        drawRoundRect(
            color = color.copy(alpha = 0.15f / i), // Чем шире, тем прозрачнее
            topLeft = Offset(topLeftX - spread, topLeftY - spread),
            size = Size(width + spread * 2, height + spread * 2),
            cornerRadius = CornerRadius(radius + spread)
        )
    }

    // 2. Рисуем саму яркую "колбу" лампы
    drawRoundRect(
        color = color,
        topLeft = Offset(topLeftX, topLeftY),
        size = Size(width, height),
        cornerRadius = CornerRadius(radius)
    )

    // 3. Рисуем белый блик по центру (добавляет эффект стекла)
        /*drawRoundRect(
        color = Color.White.copy(alpha = 0.3f),
        topLeft = Offset(center.x - width * 0.2f, center.y - height * 0.4f),
        size = Size(width * 0.4f, height * 0.8f),
        cornerRadius = CornerRadius(radius * 0.5f)
    )*/
}

// СТАРЫЕ функции (оставь их для DIZZY и SAD)
fun DrawScope.drawSadArc(color: Color) {
    drawArc(
        color = color, startAngle = 20f, sweepAngle = 140f, useCenter = false,
        style = Stroke(width = 25f, cap = StrokeCap.Round),
        size = Size(size.width, size.height * 1.2f), topLeft = Offset(0f, -size.height * 0.3f)
    )
}