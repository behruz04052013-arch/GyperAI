
package com.gyperai.camera

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import ai.onnxruntime.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private val executor = Executors.newSingleThreadExecutor()
    private var ortSession: OrtSession? = null
    private val env = OrtEnvironment.getEnvironment()

    companion object {
        private const val PICK_IMAGE = 1001
        private const val PICK_ZOOM = 1002
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(12, 12, 16))
        }

        val title = TextView(this).apply {
            text = "GyperAI Camera"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "AI Photography Engine"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(subtitle)

        val features = listOf(
            "📸 Samsung Camera",
            "✨ AI Enhance",
            "🔍 Super Zoom",
            "🤖 AI Photo Analysis",
            "🖼 Gallery"
        )

        features.forEach { feature ->
            val button = Button(this).apply {
                text = feature
                textSize = 16f

                setOnClickListener {
                    when {
                        feature.contains("Super Zoom") ->
                            openGallery(true)

                        feature.contains("AI Enhance") ||
                        feature.contains("Gallery") ->
                            openGallery(false)
                    }
                }
            }

            layout.addView(button)
        }

        setContentView(layout)
    }

    private fun openGallery(superZoom: Boolean) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
        }

        startActivityForResult(
            Intent.createChooser(intent, "Выбери фотографию"),
            if (superZoom) PICK_ZOOM else PICK_IMAGE
        )
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if ((requestCode == PICK_IMAGE ||
             requestCode == PICK_ZOOM) &&
            resultCode == RESULT_OK) {

            val uri = data?.data ?: return
            val superZoom = requestCode == PICK_ZOOM

            Toast.makeText(
                this,
                if (superZoom)
                    "GyperAI Super Zoom запускается..."
                else
                    "GyperAI AI Enhance запускается...",
                Toast.LENGTH_SHORT
            ).show()

            executor.execute {
                try {
                    val orientation =
                        contentResolver.openInputStream(uri)?.use {
                            ExifInterface(it).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        } ?: ExifInterface.ORIENTATION_NORMAL

                    val bitmap =
                        contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        } ?: throw Exception("Не удалось открыть фото")

                    val matrix = Matrix()

                    when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 ->
                            matrix.setRotate(90f)

                        ExifInterface.ORIENTATION_ROTATE_180 ->
                            matrix.setRotate(180f)

                        ExifInterface.ORIENTATION_ROTATE_270 ->
                            matrix.setRotate(270f)
                    }

                    val correctedBitmap = Bitmap.createBitmap(
                        bitmap,
                        0,
                        0,
                        bitmap.width,
                        bitmap.height,
                        matrix,
                        true
                    )

                    val inputBitmap = if (superZoom) {
                        cropForZoom(correctedBitmap)
                    } else {
                        correctedBitmap
                    }

                    val result = enhance(inputBitmap)
                    val saved = saveImage(result, superZoom)

                    runOnUiThread {
                        Toast.makeText(
                            this,
                            if (saved)
                                "GyperAI: результат сохранён!"
                            else
                                "Не удалось сохранить фото",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                } catch (e: Exception) {
                    runOnUiThread {
                        Toast.makeText(
                            this,
                            "Ошибка: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun cropForZoom(original: Bitmap): Bitmap {
        val cropWidth = (original.width * 0.5f)
            .toInt().coerceAtLeast(1)

        val cropHeight = (original.height * 0.5f)
            .toInt().coerceAtLeast(1)

        val left = (original.width - cropWidth) / 2
        val top = (original.height - cropHeight) / 2

        return Bitmap.createBitmap(
            original,
            left,
            top,
            cropWidth,
            cropHeight
        )
    }

    private fun getSession(): OrtSession {
        if (ortSession == null) {
            val model = assets.open(
                "realesr-general-x4v3.onnx"
            ).use {
                it.readBytes()
            }

            val options = OrtSession.SessionOptions()

            try {
                options.setIntraOpNumThreads(2)
                ortSession = env.createSession(model, options)
            } finally {
                options.close()
            }
        }

        return ortSession!!
    }

    private fun enhance(original: Bitmap): Bitmap {

        val scale = minOf(
            1f,
            256f / maxOf(original.width, original.height)
        )

        val width = (original.width * scale)
            .toInt().coerceAtLeast(1)

        val height = (original.height * scale)
            .toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createScaledBitmap(
            original, width, height, true
        )

        val pixels = IntArray(width * height)

        bitmap.getPixels(
            pixels, 0, width, 0, 0, width, height
        )

        val plane = width * height
        val input = FloatArray(3 * plane)

        for (i in pixels.indices) {
            val pixel = pixels[i]

            input[i] = Color.red(pixel) / 255f
            input[plane + i] = Color.green(pixel) / 255f
            input[2 * plane + i] = Color.blue(pixel) / 255f
        }

        val buffer = ByteBuffer.allocateDirect(
            input.size * 4
        ).order(ByteOrder.nativeOrder()).asFloatBuffer()

        buffer.put(input)
        buffer.rewind()

        val session = getSession()

        OnnxTensor.createTensor(
            env,
            buffer,
            longArrayOf(
                1, 3,
                height.toLong(),
                width.toLong()
            )
        ).use { tensor ->

            session.run(
                mapOf("input" to tensor)
            ).use { output ->

                val resultTensor =
                    output.get(0) as OnnxTensor

                val shape =
                    (resultTensor.info as TensorInfo).shape

                val outHeight = shape[2].toInt()
                val outWidth = shape[3].toInt()
                val outPlane = outHeight * outWidth

                val values = FloatArray(3 * outPlane)
                resultTensor.floatBuffer.get(values)

                val outputPixels = IntArray(outPlane)

                for (i in 0 until outPlane) {
                    val r = (values[i] * 255f)
                        .roundToInt().coerceIn(0, 255)

                    val g = (values[outPlane + i] * 255f)
                        .roundToInt().coerceIn(0, 255)

                    val b = (values[2 * outPlane + i] * 255f)
                        .roundToInt().coerceIn(0, 255)

                    outputPixels[i] = Color.rgb(r, g, b)
                }

                return Bitmap.createBitmap(
                    outWidth,
                    outHeight,
                    Bitmap.Config.ARGB_8888
                ).apply {
                    setPixels(
                        outputPixels,
                        0,
                        outWidth,
                        0,
                        0,
                        outWidth,
                        outHeight
                    )
                }
            }
        }
    }

    private fun saveImage(
        bitmap: Bitmap,
        superZoom: Boolean
    ): Boolean {

        val prefix = if (superZoom) {
            "GyperAI_SuperZoom"
        } else {
            "GyperAI_Enhance"
        }

        val values = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "${prefix}_${System.currentTimeMillis()}.jpg"
            )

            put(
                MediaStore.Images.Media.MIME_TYPE,
                "image/jpeg"
            )

            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "Pictures/GyperAI"
            )
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: return false

        return contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                95,
                it
            )
        } ?: false
    }

    override fun onDestroy() {
        executor.shutdown()
        ortSession?.close()
        super.onDestroy()
    }
}
