package com.gyperai.camera

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        private const val PICK_IMAGE = 1001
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
                    if (feature.contains("AI Enhance")) {
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "image/*"
                        }
                        startActivityForResult(
                            Intent.createChooser(intent, "Выбери фотографию"),
                            PICK_IMAGE
                        )
                    }
                }
            }

            layout.addView(button)
        }

        setContentView(layout)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK) {
            val imageUri = data?.data

            if (imageUri != null) {
                Toast.makeText(
                    this,
                    "Фото выбрано! Следующий этап: AI-обработка.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
