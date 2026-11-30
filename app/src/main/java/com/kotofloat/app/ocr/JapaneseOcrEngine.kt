package com.kotofloat.app.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.tasks.await

class JapaneseOcrEngine {

    private val recognizer: TextRecognizer =
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())

    suspend fun recognize(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = recognizer.process(image).await()

        val sortedBlocks = result.textBlocks
            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))

        val lines = mutableListOf<String>()
        for (block in sortedBlocks) {
            for (line in block.lines) {
                val text = line.text.trim()
                if (text.isNotEmpty() && !isNoiseLine(text)) {
                    lines.add(text)
                }
            }
        }
        return lines.joinToString("\n").trim()
    }

    private fun isNoiseLine(text: String): Boolean {
        // Filter out standalone timestamps like 21:35, battery %, or single punctuation
        if (text.matches(Regex("^\\d{1,2}:\\d{2}$"))) return true
        if (text.matches(Regex("^\\d{1,3}%$"))) return true
        if (text.length == 1 && !TextChangeDetector.containsKanaOrCjk(text)) return true
        return false
    }

    fun close() {
        recognizer.close()
    }
}
