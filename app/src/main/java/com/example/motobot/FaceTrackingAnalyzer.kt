package com.example.motobot

import android.annotation.SuppressLint
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import android.util.Log

class FaceTrackingAnalyzer(
    private val onFaceTracked: (isVisible: Boolean, offsetX: Float, offsetY: Float) -> Unit
) : ImageAnalysis.Analyzer {

    // Настраиваем детектор: нам нужна только скорость и контуры лица
    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .build()

    private val detector = FaceDetection.getClient(options)

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        try {
// 1. Магия CameraX: превращаем кадр в картинку Bitmap.
            // ВНИМАНИЕ: На этом этапе CameraX УЖЕ поворачивает её правильно!
            val bitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees

            // 2. Создаем InputImage
            // УДАЛИ старую строчку: val image = InputImage.fromBitmap(bitmap, rotation)
            // ДОБАВЬ НОВУЮ: Жестко передаем 0, так как картинка УЖЕ ровная!
            val image = InputImage.fromBitmap(bitmap, 0)

            Log.d("MotoBot_Camera", "Кадр пошел в нейросеть. Формат: Bitmap, Поворот: $rotation")

            detector.process(image)
                .addOnSuccessListener { faces ->
                    if (faces.isNotEmpty()) {
                        val face = faces.first()
                        val bounds = face.boundingBox

                        val centerX = image.width / 2f
                        val centerY = image.height / 2f

                        val faceCenterX = bounds.exactCenterX()
                        val faceCenterY = bounds.exactCenterY()

                        val offsetX = -(faceCenterX - centerX) * 0.15f
                        val offsetY = (faceCenterY - centerY) * 0.15f

                        Log.d("MotoBot_Zrenie", "Вижу лицо: true | Смещение X: $offsetX, Y: $offsetY")
                        onFaceTracked(true, offsetX, offsetY)
                    } else {
                        Log.d("MotoBot_Zrenie", "Вижу лицо: false | Смещение X: 0.0, Y: 0.0")
                        onFaceTracked(false, 0f, 0f)
                    }
                }
                .addOnFailureListener {
                    Log.e("MotoBot_Zrenie", "Ошибка распознавания!", it)
                    onFaceTracked(false, 0f, 0f)
                }
                .addOnCompleteListener {
                    imageProxy.close() // Закрываем кадр в любом случае
                }
        } catch (e: Exception) {
            Log.e("MotoBot_Camera", "Ошибка конвертации Bitmap", e)
            imageProxy.close()
            onFaceTracked(false, 0f, 0f)
        }
    }
}