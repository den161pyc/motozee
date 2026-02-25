package com.example.motobot // ЗАМЕНИ НА СВОЙ ПАКЕТ

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import ai.picovoice.porcupine.PorcupineManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.content.Context
import kotlin.math.sqrt
import androidx.camera.core.CameraSelector
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.example.motobot.ui.theme.MotoBotTheme
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.CameraController
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.runtime.remember

enum class WeatherState {
    NONE, RAIN, SNOW, SUN, CLOUDY
}

class BotViewModel : ViewModel() {
    private val _botState = MutableStateFlow(BotState.IDLE)
    val botState: StateFlow<BotState> = _botState.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText: StateFlow<String> = _spokenText.asStateFlow()

    // 2. Добавляем состояние погоды
    private val _weatherState = MutableStateFlow(WeatherState.NONE)
    val weatherState: StateFlow<WeatherState> = _weatherState.asStateFlow()

    // Переменная для хранения физического смещения глаз
    private val _isShaking = MutableStateFlow(false)
    val isShaking: StateFlow<Boolean> = _isShaking.asStateFlow()

    // --- ЗРЕНИЕ (Слежение за лицом) ---
    private val _isFaceVisible = MutableStateFlow(false)
    val isFaceVisible: StateFlow<Boolean> = _isFaceVisible.asStateFlow()

    private val _faceOffsetX = MutableStateFlow(0f)
    val faceOffsetX: StateFlow<Float> = _faceOffsetX.asStateFlow()

    private val _faceOffsetY = MutableStateFlow(0f)
    val faceOffsetY: StateFlow<Float> = _faceOffsetY.asStateFlow()

    fun updateFaceTracking(isVisible: Boolean, x: Float, y: Float) {
        // Проверяем, находится ли бот в режиме прослушивания
        // ВНИМАНИЕ: Замени 'BotState.LISTENING' на твой реальный стейт!
        if (botState.value == BotState.LISTENING) {
            // Бот слушает: применяем смещение зрачков
            if (isVisible) {
                _faceOffsetX.value = x
                _faceOffsetY.value = y
            } else {
                // Лицо потерялось - возвращаем глаза в центр
                _faceOffsetX.value = 0f
                _faceOffsetY.value = 0f
            }
        } else {
            // Бот НЕ слушает (спит, говорит и т.д.): жестко держим зрачки по центру
            _faceOffsetX.value = 0f
            _faceOffsetY.value = 0f
        }
    }

    fun setShaking(shaking: Boolean) {
        _isShaking.value = shaking
    }

    // Функция, которая срабатывает, когда мы перестали трясти телефон
    fun onShakeStopped(tts: android.speech.tts.TextToSpeech) {
        _botState.value = BotState.DIZZY
        _spokenText.value = "Кажется, меня укачало!"
        // Озвучиваем фразу
        tts.speak("Кажется, меня укачало!", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "MOTO_RESPONSE")
    }

    private val generativeModel = GenerativeModel(
        modelName = "gemini-2.5-flash",
        apiKey = BuildConfig.GEMINI_API_KEY,
        systemInstruction = content {
            text("Ты — маленький, милый настольный робот-помощник по имени МотоЗи. Отвечай коротко, на русском языке. Свой ответ всегда начинай с тега эмоции в квадратных скобках. Доступные эмоции: [HAPPY], [SAD], [THINKING], [IDLE]. Пример: '[HAPPY] Привет! Я готов играть!'")
        }
    )

    fun setState(state: BotState) { _botState.value = state }
    fun setSpokenText(text: String) { _spokenText.value = text }

    // 3. Функция для смены погоды
    fun setWeather(weather: WeatherState) {
        _weatherState.value = weather
        // Если погода плохая, робот может автоматически загрустить
        if (weather == WeatherState.RAIN || weather == WeatherState.SNOW) {
            if (_botState.value == BotState.IDLE) setState(BotState.SAD)
        } else if (weather == WeatherState.SUN) {
            if (_botState.value == BotState.SAD) setState(BotState.IDLE)
        }
    }

    fun askGemini(userText: String, onTextReadyToSpeak: (String) -> Unit) {
        _botState.value = BotState.THINKING
        _spokenText.value = "Думаю..."

        viewModelScope.launch {
            try {
                val response = generativeModel.generateContent(userText)
                val responseText = response.text ?: "[IDLE] Я ничего не придумал."
                val (emotion, cleanText) = parseResponse(responseText)

                _botState.value = emotion
                _spokenText.value = cleanText
                onTextReadyToSpeak(cleanText)
            } catch (e: Exception) {
                Log.e("MotoBot_API", "Ошибка Gemini", e)
                _botState.value = BotState.SAD
                _spokenText.value = "Ошибка сети..."
                onTextReadyToSpeak("У меня проблемы с интернетом.")
            }
        }
    }

    private fun parseResponse(fullText: String): Pair<BotState, String> {
        val regex = Regex("\\[(.*?)\\]")
        val match = regex.find(fullText)
        var state = BotState.SPEAKING
        var cleanText = fullText
        if (match != null) {
            val tag = match.groupValues[1]
            state = try { BotState.valueOf(tag) } catch (e: Exception) { BotState.SPEAKING }
            cleanText = fullText.replace(match.value, "").trim()
        }
        return Pair(state, cleanText)
    }
}

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener, SensorEventListener {

    private lateinit var tts: TextToSpeech
    private lateinit var speechRecognizer: SpeechRecognizer
    private var isListening = false
    private val viewModel: BotViewModel by viewModels()

    // Переменная для Picovoice
    private var porcupineManager: PorcupineManager? = null

    // ДОБАВЛЯЕМ ПЕРЕМЕННЫЕ ДЛЯ СЕНСОРА:
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var isShaking = false
    private var lastShakeTime = 0L

    private lateinit var cameraExecutor: ExecutorService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // ИНИЦИАЛИЗАЦИЯ АКСЕЛЕРОМЕТРА:
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        tts = TextToSpeech(this, this)
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        val requestPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean -> // <--- ДОБАВЬ : Boolean
                if (isGranted) {
                    initPorcupine()
                }
            }

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            initPorcupine() // Запускаем фоновое прослушивание, если есть права
        }

        cameraExecutor = Executors.newSingleThreadExecutor()

        // Запрашиваем разрешение на камеру
        val requestCameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                //startCamera() // Если разрешили - запускаем!
            } else {
                Toast.makeText(this, "Нужна камера для слежения взглядом!", Toast.LENGTH_SHORT).show()
            }
        }

        // Проверяем, есть ли уже разрешение
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            //startCamera()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }

        setContent {
            MotoBotTheme {
                val state by viewModel.botState.collectAsState()
                val text by viewModel.spokenText.collectAsState()
                val weather by viewModel.weatherState.collectAsState()
                val isShaking by viewModel.isShaking.collectAsState()
                val faceOffsetX by viewModel.faceOffsetX.collectAsState()
                val faceOffsetY by viewModel.faceOffsetY.collectAsState()

// 1. ПОДГОТАВЛИВАЕМ УМНЫЙ КОНТРОЛЛЕР КАМЕРЫ
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val cameraController = remember {
                    LifecycleCameraController(context).apply {
                        // Просто включаем Анализ кадров (Экран включится сам)
                        setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                        cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

                        // Наш зрительный нерв работает в штатном режиме
                        setImageAnalysisAnalyzer(
                            cameraExecutor,
                            FaceTrackingAnalyzer { isVisible, x, y ->
                                viewModel.updateFaceTracking(isVisible, x, y)
                            }
                        )
                    }
                }

                // 1. УБИРАЕМ ЧЕРНЫЙ ФОН
                Box(modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {

                    // 1. Камера-шпион (работает на полном экране под интерфейсом)
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                                controller = cameraController
                                cameraController.bindToLifecycle(lifecycleOwner)
                            }
                        }
                    )

                    BotScreen(
                        state = state,
                        weatherState = weather, // 2. Передаем погоду в экран
                        text = text,
                        isShaking = isShaking,
                        faceOffsetX = faceOffsetX, // <--- НОВОЕ
                        faceOffsetY = faceOffsetY, // <--- НОВОЕ
                        onClick = {
                            if (!isListening && state == BotState.IDLE) {
                                startGoogleRecognizer(viewModel) // Включаем по клику
                            }
                        },
                        onDoubleTap = {
                            // Твой код для головокружения (оставляем без изменений)
                            if (!isListening) {
                                lifecycleScope.launch {
                                    viewModel.setState(BotState.DIZZY)
                                    viewModel.setSpokenText("Ой! За что?")
                                    tts.speak(
                                        "Ой! За что?",
                                        TextToSpeech.QUEUE_FLUSH,
                                        null,
                                        "MOTO_RESPONSE"
                                    )
                                }
                            }
                        },
                        onPet = {
                            // Твой код для поглаживания (оставляем без изменений)
                            if (!isListening) {
                                lifecycleScope.launch {
                                    viewModel.setState(BotState.LOVE)
                                    viewModel.setSpokenText("Мррр... мррр...")
                                    try {
                                        val mediaPlayer =
                                            MediaPlayer.create(this@MainActivity, R.raw.purr)
                                        mediaPlayer.start()
                                        mediaPlayer.setOnCompletionListener { mp: MediaPlayer ->
                                            mp.release()
                                            if (viewModel.botState.value == BotState.LOVE) {
                                                viewModel.setState(BotState.IDLE)
                                                viewModel.setSpokenText("")
                                            }
                                        }
                                    } catch (e: Exception) {
                                    }
                                }
                            }
                        },
                        onSettingsClick = {
                            // ИСПРАВЛЕННЫЙ ТЕСТ: Переключаем погоду по кругу с учетом CLOUDY
                            val nextWeather = when (weather) {
                                WeatherState.NONE -> WeatherState.RAIN
                                WeatherState.RAIN -> WeatherState.SNOW
                                WeatherState.SNOW -> WeatherState.SUN
                                WeatherState.SUN -> WeatherState.CLOUDY // Солнце меняем на облака
                                WeatherState.CLOUDY -> WeatherState.NONE // Облака выключают погоду
                            }
                            viewModel.setWeather(nextWeather)
                            Toast.makeText(
                                this@MainActivity,
                                "Погода: $nextWeather",
                                Toast.LENGTH_SHORT
                            )
                                .show()
                        }
                    )
                }
            }
        }
    }


    // Инициализация Picovoice
// Инициализация Picovoice с подробными логами
    private fun initPorcupine() {
        Log.d("MotoBot_Pico", "1. Попытка инициализации Picovoice...")
        try {
            val apiKey = BuildConfig.PICOVOICE_API_KEY
            // Выводим первые 5 символов ключа, чтобы убедиться, что он считался не пустым
            Log.d("MotoBot_Pico", "2. Ключ API: >${apiKey.take(5)}...<")

            porcupineManager = PorcupineManager.Builder()
                .setAccessKey(apiKey)
                .setKeywordPath("motozi.ppn")
                .setSensitivity(0.7f) // Если не будет слышать, потом поднимем до 0.8f
                .build(applicationContext) { keywordIndex: Int ->
                    Log.d("MotoBot_Pico", "5. УРА! УСЛЫШАЛ WAKE WORD!")
                    runOnUiThread {
                        onWakeWordDetected()
                    }
                }

            Log.d("MotoBot_Pico", "3. Модель построена, пытаюсь включить микрофон...")
            porcupineManager?.start()
            Log.d("MotoBot_Pico", "4. Picovoice УСПЕШНО ЗАПУЩЕН и слушает тишину!")

        } catch (e: Exception) {
            // Если что-то пошло не так, ловим точную причину
            Log.e("MotoBot_Pico", "ОШИБКА Picovoice: ${e.message}", e)
        }
    }

    private fun onWakeWordDetected() {
        // Останавливаем фоновое прослушивание
        try {
            porcupineManager?.stop()
        } catch (e: Exception) {
        }

        viewModel.setState(BotState.LISTENING)
        viewModel.setSpokenText("Да?")

        // Можем воспроизвести звук отклика или просто запустить Google
        tts.speak("Да?", TextToSpeech.QUEUE_FLUSH, null, "MOTO_WAKE")

        // Запускаем стандартный микрофон с небольшой задержкой, чтобы успел сказать "Да?"
        lifecycleScope.launch {
            delay(500)
            startGoogleRecognizer(viewModel)
        }
    }

    // Это теперь просто стандартный запуск Google Распознавателя (на 1 раз)
    private fun startGoogleRecognizer(viewModel: BotViewModel) {
        if (isListening) return

        viewModel.setState(BotState.LISTENING)
        viewModel.setSpokenText("Слушаю команду...")

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                viewModel.setState(BotState.IDLE)
                viewModel.setSpokenText("")
                // Команда не распознана - снова включаем Picovoice
                try {
                    porcupineManager?.start()
                } catch (e: Exception) {
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val cleanCommand = matches?.firstOrNull() ?: ""

                if (cleanCommand.isNotEmpty()) {
                    viewModel.askGemini(cleanCommand) { textToSpeak: String ->
                        tts.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, "MOTO_RESPONSE")
                    }
                } else {
                    viewModel.setState(BotState.IDLE)
                    try {
                        porcupineManager?.start()
                    } catch (e: Exception) {
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer.startListening(intent)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("ru", "RU")

            // Наши настройки "милоты"
            tts.setPitch(1.8f)
            tts.setSpeechRate(1.15f)

            // --- ПРОГРАММНАЯ СМЕНА ГОЛОСА ---
            try {
                // Ищем все русские голоса
                val ruVoices = tts.voices.filter { it.locale.language == "ru" }.toList()

                if (ruVoices.isNotEmpty()) {
                    // ruVoices - это список.
                    // [0] - обычно стандартный голос.
                    // [1], [2], [3] - альтернативные голоса (женские/мужские).
                    // Давай попробуем взять вариант под номером 1.
                    // Если выдаст ошибку, он безопасно вернется к нулевому.
                    val targetVoice = ruVoices.getOrNull(2) ?: ruVoices[0]

                    tts.voice = targetVoice
                    Log.d("MotoBot_Voice", "Успешно установлен голос: ${targetVoice.name}")
                }
            } catch (e: Exception) {
                Log.e("MotoBot_Voice", "Ошибка при выборе голоса", e)
            }
            // ---------------------------------

            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                // ... твой код onStart, onDone, onError остается без изменений ...
                override fun onStart(utteranceId: String?) {}

                override fun onDone(utteranceId: String?) {
                    lifecycleScope.launch(Dispatchers.Main) {
                        if (utteranceId == "MOTO_RESPONSE") {
                            viewModel.setState(BotState.IDLE)
                            viewModel.setSpokenText("")
                            try {
                                porcupineManager?.start()
                            } catch (e: Exception) {
                            }
                        }
                    }
                }

                override fun onError(utteranceId: String?) {}
            })
        }
    }

    // Включаем сенсор, когда открываем приложение
    override fun onResume() {
        super.onResume()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    // Выключаем сенсор, когда сворачиваем (чтобы не жрал батарею)
    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    // --- ЛОГИКА ТРЯСКИ ---
    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            // МЫ УДАЛИЛИ ПРИВЯЗКУ К НАКЛОНУ (setEyeOffset), глаза больше не дергаются сами!

            val gX = x / SensorManager.GRAVITY_EARTH
            val gY = y / SensorManager.GRAVITY_EARTH
            val gZ = z / SensorManager.GRAVITY_EARTH
            val gForce = sqrt((gX * gX + gY * gY + gZ * gZ).toDouble()).toFloat()

            if (gForce > 2.5f) { // Тряска началась
                lastShakeTime = System.currentTimeMillis()
                if (!viewModel.isShaking.value) {
                    viewModel.setShaking(true) // Включаем анимацию
                    viewModel.setState(BotState.LISTENING) // Глаза от страха становятся широкими
                    viewModel.setSpokenText("Ой-ой-ой!")
                }
            } else if (viewModel.isShaking.value && System.currentTimeMillis() - lastShakeTime > 800) {
                // Тряска прекратилась (прошло 800 мс покоя)
                viewModel.setShaking(false) // Запускаем плавную остановку глаз
                viewModel.onShakeStopped(tts) // Вызываем крестики и фразу укачивания
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        tts.shutdown()
        speechRecognizer.destroy()
        cameraExecutor.shutdown()
        try {
            porcupineManager?.delete()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
