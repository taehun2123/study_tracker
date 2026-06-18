package kr.ac.pusan.sw_term.domain

import android.content.Context
import com.google.mlkit.vision.face.Face
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class FocusClassifier(context: Context) : Closeable {
    private val interpreter: Interpreter? = runCatching {
        Interpreter(loadModel(context), Interpreter.Options().setNumThreads(2)).also {
            it.allocateTensors()
        }
    }.getOrNull()

    private val inputShape: IntArray = interpreter?.getInputTensor(0)?.shape() ?: intArrayOf(1, FALLBACK_INPUT_SIZE)
    private val inputType: DataType = interpreter?.getInputTensor(0)?.dataType() ?: DataType.FLOAT32
    private val outputShape: IntArray = interpreter?.getOutputTensor(0)?.shape() ?: intArrayOf(1, 2)
    private val outputType: DataType = interpreter?.getOutputTensor(0)?.dataType() ?: DataType.FLOAT32
    private val inputValueCount = tensorValueCount(inputShape).coerceAtLeast(1)
    private val outputValueCount = tensorValueCount(outputShape).coerceAtLeast(1)

    fun classify(faces: List<Face>): FocusEventType {
        val heuristic = heuristicClassify(faces)
        val face = faces.firstOrNull() ?: return FocusEventType.FACE_MISSING
        if (faces.size > 1) return FocusEventType.MULTIPLE_FACES
        val model = interpreter ?: return heuristic
        if (inputType != DataType.FLOAT32 || outputType != DataType.FLOAT32) return heuristic

        return runCatching {
            val input = ByteBuffer.allocateDirect(inputValueCount * FLOAT_BYTES)
                .order(ByteOrder.nativeOrder())
            buildFeatureVector(face, faces.size, inputValueCount).forEach { input.putFloat(it) }
            input.rewind()

            val output = ByteBuffer.allocateDirect(outputValueCount * FLOAT_BYTES)
                .order(ByteOrder.nativeOrder())
            model.run(input, output)
            output.rewind()
            val scores = FloatArray(outputValueCount) { output.float }
            eventFromScores(scores, heuristic)
        }.getOrDefault(heuristic)
    }

    override fun close() {
        interpreter?.close()
    }

    private fun buildFeatureVector(face: Face, faceCount: Int, size: Int): FloatArray {
        val leftEye = face.leftEyeOpenProbability ?: DEFAULT_OPEN_EYE_PROBABILITY
        val rightEye = face.rightEyeOpenProbability ?: DEFAULT_OPEN_EYE_PROBABILITY
        val smile = face.smilingProbability ?: 0f
        val yaw = normalizedAngle(face.headEulerAngleY, HEAD_AWAY_ANGLE)
        val roll = normalizedAngle(face.headEulerAngleZ, HEAD_AWAY_ANGLE)
        val pitch = normalizedAngle(face.headEulerAngleX, HEAD_AWAY_ANGLE)
        val eyesClosed = if (leftEye < EYE_CLOSED_THRESHOLD && rightEye < EYE_CLOSED_THRESHOLD) 1f else 0f
        val features = floatArrayOf(
            leftEye.coerceIn(0f, 1f),
            rightEye.coerceIn(0f, 1f),
            ((leftEye + rightEye) / 2f).coerceIn(0f, 1f),
            eyesClosed,
            yaw,
            roll,
            pitch,
            smile.coerceIn(0f, 1f),
            faceCount.coerceAtMost(3) / 3f
        )
        return FloatArray(size) { index ->
            features.getOrElse(index) { 0f }
        }
    }

    private fun eventFromScores(scores: FloatArray, fallback: FocusEventType): FocusEventType {
        if (scores.isEmpty()) return fallback
        val bestIndex = scores.indices.maxByOrNull { scores[it] } ?: return fallback
        return when (scores.size) {
            1 -> if (scores[0] >= BINARY_DISTRACTION_THRESHOLD) fallbackDistraction(fallback) else FocusEventType.FOCUSED
            2 -> if (bestIndex == 0) FocusEventType.FOCUSED else fallbackDistraction(fallback)
            else -> when (bestIndex) {
                0 -> FocusEventType.FOCUSED
                1 -> FocusEventType.SLEEPY
                2 -> FocusEventType.HEAD_AWAY
                3 -> FocusEventType.FACE_MISSING
                else -> fallback
            }
        }
    }

    private fun fallbackDistraction(fallback: FocusEventType): FocusEventType =
        if (fallback == FocusEventType.FOCUSED) FocusEventType.SLEEPY else fallback

    private fun heuristicClassify(faces: List<Face>): FocusEventType {
        val face = faces.firstOrNull() ?: return FocusEventType.FACE_MISSING
        if (faces.size > 1) return FocusEventType.MULTIPLE_FACES
        val leftEye = face.leftEyeOpenProbability
        val rightEye = face.rightEyeOpenProbability
        val eyesClosed = leftEye != null &&
            rightEye != null &&
            leftEye < EYE_CLOSED_THRESHOLD &&
            rightEye < EYE_CLOSED_THRESHOLD
        val headAway = kotlin.math.abs(face.headEulerAngleY) >= HEAD_AWAY_ANGLE ||
            kotlin.math.abs(face.headEulerAngleZ) >= HEAD_AWAY_ANGLE
        return when {
            eyesClosed -> FocusEventType.SLEEPY
            headAway -> FocusEventType.HEAD_AWAY
            else -> FocusEventType.FOCUSED
        }
    }

    private fun normalizedAngle(angle: Float, maxAngle: Float): Float =
        (kotlin.math.abs(angle) / maxAngle).coerceIn(0f, 1f)

    private fun tensorValueCount(shape: IntArray): Int =
        shape.fold(1) { acc, value -> acc * value.coerceAtLeast(1) }

    private fun loadModel(context: Context): ByteBuffer {
        return runCatching {
            val descriptor = context.assets.openFd(MODEL_ASSET)
            descriptor.use {
                it.createInputStream().channel.use { channel ->
                    channel.map(FileChannel.MapMode.READ_ONLY, it.startOffset, it.declaredLength)
                }
            }
        }.getOrElse {
            val bytes = context.assets.open(MODEL_ASSET).use { stream ->
                stream.readBytes()
            }
            ByteBuffer.allocateDirect(bytes.size)
                .order(ByteOrder.nativeOrder())
                .put(bytes)
                .apply { rewind() }
        }
    }

    private companion object {
        const val MODEL_ASSET = "focus_classifier.tflite"
        const val FALLBACK_INPUT_SIZE = 9
        const val FLOAT_BYTES = 4
        const val DEFAULT_OPEN_EYE_PROBABILITY = 1f
        const val EYE_CLOSED_THRESHOLD = 0.35f
        const val HEAD_AWAY_ANGLE = 25f
        const val BINARY_DISTRACTION_THRESHOLD = 0.5f
    }
}
