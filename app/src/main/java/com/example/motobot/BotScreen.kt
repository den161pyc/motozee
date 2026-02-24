package com.example.motobot // Убедись, что пакет твой

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.abs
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
    onClick: () -> Unit,
    onDoubleTap: () -> Unit,
    onPet: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        var swipeOffset by remember { mutableFloatStateOf(0f) }

        // СЛОЙ 1: Глаза и Текст
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 80.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onClick() }, onDoubleTap = { onDoubleTap() })
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { swipeOffset = 0f },
                        onDragCancel = { swipeOffset = 0f }
                    ) { change, dragAmount ->
                        change.consume()
                        swipeOffset += dragAmount
                        if (abs(swipeOffset) > 250f) {
                            onPet()
                            swipeOffset = 0f
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(120.dp)
            ) {
                AibiEye(state = state, weatherState = weatherState, isLeft = true, isShaking = isShaking)
                AibiEye(state = state, weatherState = weatherState, isLeft = false, isShaking = isShaking)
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
fun AibiEye(state: BotState, weatherState: WeatherState, isLeft: Boolean, isShaking: Boolean) {
    var isBlinking by remember { mutableStateOf(false) }

    val isBadWeather = weatherState == WeatherState.RAIN || weatherState == WeatherState.SNOW
    val isSnowing = weatherState == WeatherState.SNOW
    val isSunny = weatherState == WeatherState.SUN
    val isCloudy = weatherState == WeatherState.CLOUDY // <--- ПРОВЕРКА НА ОБЛАКА

    val eyeColor = if (state == BotState.LOVE) Color(0xFFFF66B2) else Color.Cyan

    LaunchedEffect(state) {
        if (state == BotState.IDLE || state == BotState.LISTENING) {
            while (true) {
                delay(Random.nextLong(2000, 5000))
                isBlinking = true
                delay(150)
                isBlinking = false
            }
        }
    }

    val targetShape = when {
        isBlinking -> EyeShape.FLAT
        isBadWeather -> EyeShape.LIDDED_BASE
        isSunny -> EyeShape.SQUINT
        isCloudy -> EyeShape.NORMAL // Для облаков берем обычную форму, но прикроем снизу
        state == BotState.LISTENING -> EyeShape.WIDE
        state == BotState.HAPPY || state == BotState.LOVE -> EyeShape.SQUINT
        else -> EyeShape.NORMAL
    }

    val animSpec = tween<Dp>(durationMillis = if (isBlinking) 100 else 400, easing = FastOutSlowInEasing)
    val animWidth by animateDpAsState(targetShape.width, animSpec, label = "w")
    val animHeight by animateDpAsState(targetShape.height, animSpec, label = "h")
    val animRadius by animateDpAsState(targetShape.radius, animSpec, label = "r")

    val infiniteTransition = rememberInfiniteTransition(label = "eye_effects")
    val speakPulse by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = if (state == BotState.SPEAKING) 1.1f else 1f,
        animationSpec = infiniteRepeatable(tween(300), RepeatMode.Reverse), label = "pulse"
    )

    val shiverX by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = if (isSnowing && !isBlinking) 2f else 0f,
        animationSpec = infiniteRepeatable(tween(50), RepeatMode.Reverse), label = "shiver"
    )

    // --- ЛОГИКА СЛЕЖЕНИЯ ЗА ОБЛАКАМИ ---
    // Плавное движение глаз влево-вправо
    val cloudTrackingX by infiniteTransition.animateFloat(
        initialValue = -12f, targetValue = 12f,
        // ЗДЕСЬ ЗАМЕНИЛИ SineEasing НА FastOutSlowInEasing
        animationSpec = infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cloud_tracking"
    )

    // Если облачно - смещаем глаза вверх (-20f) и заставляем ездить влево-вправо
    val lookOffsetX = if (isCloudy && !isBlinking) cloudTrackingX else 0f
    val lookOffsetY = if (isCloudy && !isBlinking) -20f else 0f

// 1. Быстрое болтание туда-сюда (работает как моторчик в фоне)
    val rawShakeOffset by infiniteTransition.animateFloat(
        initialValue = -45f, targetValue = 45f,
        animationSpec = infiniteRepeatable(tween(70, easing = LinearEasing), RepeatMode.Reverse),
        label = "raw_shake"
    )

    // 2. Умножитель (Амплитуда). Если трясут = 1f. Если перестали - плавно падает до 0f.
    val shakeAmplitude by animateFloatAsState(
        targetValue = if (isShaking) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = LinearOutSlowInEasing), // 700 мс плавного торможения
        label = "shake_amplitude"
    )

    // 3. Итоговое смещение (моторчик умноженный на амплитуду)
    val currentShakeX = rawShakeOffset * shakeAmplitude

    // Пружинистая анимация физического смещения
    /*val animatedPhysicalOffsetX by animateFloatAsState(
        targetValue = physicalOffsetX,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 200f), // Эффект желе/пружины
        label = "physical_offset"
    )*/

// УБРАЛИ пружинную анимацию, используем сырые данные с датчика!

    Box(
        modifier = Modifier
            .size(80.dp, 100.dp)
            // ПРИБАВЛЯЕМ СЫРОЕ ФИЗИЧЕСКОЕ СМЕЩЕНИЕ (physicalOffsetX) НАПРЯМУЮ:
            .offset(x = (shiverX + lookOffsetX + currentShakeX).dp, y = lookOffsetY.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().scale(speakPulse)) {
            when {
                state == BotState.SAD && !isBadWeather -> drawSadArc(eyeColor)
                state == BotState.DIZZY && !isBadWeather -> drawDizzyCross(eyeColor)
                isBadWeather -> drawLiddedEye(eyeColor, animWidth, animHeight, animRadius, isLeft)
                isCloudy -> drawBottomLiddedEye(eyeColor, animWidth, animHeight, animRadius, isLeft)
                else -> drawAibiSolidEye(eyeColor, animWidth, animHeight, animRadius)
            }
        }
    }
}

// НОВАЯ ФУНКЦИЯ: Рисует глаз, прикрытый наклонным веком
fun DrawScope.drawLiddedEye(color: Color, width: Dp, height: Dp, radius: Dp, isLeft: Boolean) {
    // 1. Рисуем основу глаза (обычный овал)
    drawAibiSolidEye(color, width, height, radius)

    // 2. Рисуем "веко" поверх.
    // Веко - это просто черный прямоугольник, повернутый на угол.
    // Угол наклона: левый глаз наклоняем влево (-), правый вправо (+)
    val tiltAngle = if (isLeft) -15f else 15f

    // Насколько сильно веко закрывает глаз (например, верхние 45% высоты)
    val lidCoverHeight = height.toPx() * 0.45f

    rotate(degrees = tiltAngle, pivot = center) {
        drawRect(
            color = Color.Black, // Цвет фона, чтобы "стереть" часть глаза
            topLeft = Offset(
                x = center.x - width.toPx(), // Начинаем левее центра
                y = center.y - height.toPx() / 2f // Начинаем от верхней границы глаза
            ),
            size = Size(
                width = width.toPx() * 2f, // Ширина с запасом
                height = lidCoverHeight // Высота покрытия
            )
        )
    }
}

// НОВАЯ ФУНКЦИЯ: Рисует глаз, прикрытый нижним веком (скучающий/следящий взгляд)
fun DrawScope.drawBottomLiddedEye(color: Color, width: Dp, height: Dp, radius: Dp, isLeft: Boolean) {
    // 1. Рисуем основу глаза
    drawAibiSolidEye(color, width, height, radius)

    // 2. Рисуем нижнее веко
    // Делаем небольшой наклон нижнего века для реализма
    val tiltAngle = if (isLeft) 5f else -5f

    // Насколько сильно нижнее веко закрывает глаз (нижние 35% высоты)
    val lidCoverHeight = height.toPx() * 0.35f

    rotate(degrees = tiltAngle, pivot = center) {
        drawRect(
            color = Color.Black, // Стираем цветом фона
            topLeft = Offset(
                x = center.x - width.toPx(),
                y = center.y + height.toPx() / 2f - lidCoverHeight // Начинаем снизу глаза и идем вверх
            ),
            size = Size(
                width = width.toPx() * 2f,
                height = lidCoverHeight + 20f // +20f для запаса, чтобы точно перекрыть низ
            )
        )
    }
}

// Стандартный овал
fun DrawScope.drawAibiSolidEye(color: Color, width: Dp, height: Dp, radius: Dp) {
    val wPx = width.toPx()
    val hPx = height.toPx()
    val rPx = radius.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset((size.width - wPx) / 2f, (size.height - hPx) / 2f),
        size = Size(wPx, hPx),
        cornerRadius = CornerRadius(rPx, rPx)
    )
}

fun DrawScope.drawSadArc(color: Color) {
    drawArc(
        color = color, startAngle = 20f, sweepAngle = 140f, useCenter = false,
        style = Stroke(width = 25f, cap = StrokeCap.Round),
        size = Size(size.width, size.height * 1.2f), topLeft = Offset(0f, -size.height * 0.3f)
    )
}

fun DrawScope.drawDizzyCross(color: Color) {
    val stroke = 25f
    drawLine(color, Offset(10f, size.height*0.2f), Offset(size.width-10f, size.height*0.8f), stroke, StrokeCap.Round)
    drawLine(color, Offset(size.width-10f, size.height*0.2f), Offset(10f, size.height*0.8f), stroke, StrokeCap.Round)
}

// Вспомогательная функция для генерации случайных Float (Если она есть в другом файле, отсюда удали)
fun Random.nextFloat(from: Float, until: Float): Float {
    return from + this.nextFloat() * (until - from)
}