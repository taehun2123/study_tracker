package kr.ac.pusan.sw_term.domain

import android.content.Context
import com.google.mlkit.vision.face.Face
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer

class FocusClassifier(context: Context) {
    private val interpreter: Interpreter? = runCatching {
        val bytes = context.assets.open("focus_classifier.tflite").readBytes()
        Interpreter(ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            rewind()
        })
    }.getOrNull()

    fun classify(faces: List<Face>): FocusEventType {
        val face = faces.firstOrNull() ?: return FocusEventType.FACE_MISSING
        if (faces.size > 1) return FocusEventType.MULTIPLE_FACES
        val leftEye = face.leftEyeOpenProbability ?: 1f
        val rightEye = face.rightEyeOpenProbability ?: 1f
        val yaw = kotlin.math.abs(face.headEulerAngleY)
        val roll = kotlin.math.abs(face.headEulerAngleZ)

        if (interpreter != null) {
            return classifyWithModel(leftEye, rightEye, yaw, roll)
        }
        return when {
            leftEye < 0.35f && rightEye < 0.35f -> FocusEventType.SLEEPY
            yaw > 28f || roll > 25f -> FocusEventType.HEAD_AWAY
            else -> FocusEventType.FOCUSED
        }
    }

    private fun classifyWithModel(leftEye: Float, rightEye: Float, yaw: Float, roll: Float): FocusEventType {
        val input = arrayOf(floatArrayOf(leftEye, rightEye, yaw / 60f, roll / 60f))
        val output = Array(1) { FloatArray(4) }
        return runCatching {
            interpreter?.run(input, output)
            when (output[0].indices.maxBy { output[0][it] }) {
                1 -> FocusEventType.SLEEPY
                2 -> FocusEventType.HEAD_AWAY
                3 -> FocusEventType.FACE_MISSING
                else -> FocusEventType.FOCUSED
            }
        }.getOrElse {
            FocusEventType.FOCUSED
        }
    }
}
