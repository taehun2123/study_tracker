package kr.ac.pusan.sw_term

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.DistractionEventEntity
import kr.ac.pusan.sw_term.data.StudySessionEntity
import kr.ac.pusan.sw_term.domain.FocusClassifier
import kr.ac.pusan.sw_term.domain.FocusEventType
import kr.ac.pusan.sw_term.domain.FocusPenalty
import kr.ac.pusan.sw_term.domain.FocusStateTracker
import kr.ac.pusan.sw_term.domain.PatrolScheduler
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.Executors

class StudyActivity : AppCompatActivity() {
    private val repo by lazy { AppRepository.get(this) }
    private val sessionId = UUID.randomUUID().toString()
    private val tracker = FocusStateTracker()
    private val patrolScheduler = PatrolScheduler()
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private lateinit var classifier: FocusClassifier
    private lateinit var timerText: TextView
    private lateinit var statusText: TextView
    private lateinit var faceText: TextView
    private lateinit var counterText: TextView
    private lateinit var backgroundVideoView: TextureView
    private lateinit var previewView: PreviewView
    private lateinit var warningText: TextView
    private lateinit var countdownText: TextView
    private lateinit var endButton: TextView
    private lateinit var pauseButton: TextView
    private lateinit var pauseOverlay: FrameLayout
    private var videoPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var pendingVideo: VideoRequest? = null
    private var videoRequestVersion = 0
    private var faceDetector: FaceDetector? = null
    private var timerJob: Job? = null
    private var patrolJob: Job? = null
    private var warningCountdownJob: Job? = null
    private var presenceJob: Job? = null
    private var startedAt: Long = 0L
    private var activeStartedAt: Long = 0L
    private var accumulatedActiveMs: Long = 0L
    private var cameraMode = false
    private var warningActive = false
    private var sleepyStartedAt: Long = -1L
    private var paused = false
    private var finishingStudy = false
    private var activityDestroyed = false

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraMode = granted
        if (granted) startCamera() else startPatrolMode()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityDestroyed = false
        classifier = FocusClassifier(this)
        startedAt = System.currentTimeMillis()
        activeStartedAt = startedAt
        setContentView(buildUi())
        maybeEnableDnd()
        startTimer()
        startPresenceUpdates()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraMode = true
            startCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.setBackgroundColor(Ui.TILE)
        backgroundVideoView = TextureView(this).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    videoSurface = Surface(surface)
                    pendingVideo?.let { startTextureVideo(it) }
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    videoPlayer?.let { configureVideoTransform(it.videoWidth, it.videoHeight) }
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    videoPlayer?.release()
                    videoPlayer = null
                    videoSurface?.release()
                    videoSurface = null
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
            layoutParams = FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)
        }
        root.addView(backgroundVideoView)
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            background = Ui.rounded(0xAA000000.toInt(), dp(18), 0x66FFFFFF, 1)
            elevation = dp(12).toFloat()
            alpha = 1f
            layoutParams = FrameLayout.LayoutParams(dp(124), dp(168), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(18)
                bottomMargin = dp(112)
            }
        }
        root.addView(previewView)
        warningText = TextView(this).apply {
            text = ""
            textSize = 30f
            setTextColor(android.graphics.Color.WHITE)
            typeface = Ui.displayTypeface(this@StudyActivity)
            gravity = Gravity.CENTER
            alpha = 0f
            translationY = -dp(18).toFloat()
            setShadowLayer(18f, 0f, 2f, 0x99000000.toInt())
        }
        root.addView(
            warningText,
            FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = dp(92)
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        )
        timerText = TextView(this).apply {
            text = "00:00:00"
            textSize = 52f
            setTextColor(android.graphics.Color.WHITE)
            typeface = Ui.displayTypeface(this@StudyActivity)
            gravity = Gravity.CENTER
            letterSpacing = -0.01f
            setShadowLayer(18f, 0f, 2f, 0x99000000.toInt())
        }
        root.addView(
            timerText,
            FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        )
        statusText = TextView(this).apply {
            text = "현재 상태: 준비 중"
            textSize = 15f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
            typeface = Ui.textTypeface(this@StudyActivity)
            setShadowLayer(12f, 0f, 2f, 0x99000000.toInt())
        }
        root.addView(
            statusText,
            FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
                topMargin = dp(74)
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        )
        faceText = TextView(this).apply {
            text = "얼굴 감지: 확인 중"
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
            typeface = Ui.textTypeface(this@StudyActivity)
        }
        counterText = TextView(this).apply {
            text = "이탈 0회 · 졸림 0회 · 경고 0회"
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
            typeface = Ui.textTypeface(this@StudyActivity)
        }
        root.addView(
            counterText,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(100)
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        )
        countdownText = TextView(this).apply {
            text = ""
            textSize = 22f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Ui.textTypeface(this@StudyActivity)
            alpha = 0f
            translationY = dp(20).toFloat()
            setShadowLayer(18f, 0f, 2f, 0x99000000.toInt())
        }
        root.addView(
            countdownText,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(142)
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        )
        endButton = TextView(this).apply {
            text = "공부 종료"
            textSize = 15f
            setTextColor(android.graphics.Color.WHITE)
            typeface = Ui.textTypeface(this@StudyActivity)
            gravity = Gravity.CENTER
            background = Ui.rounded(0x66000000, dp(999), 0x55FFFFFF, 1)
            isClickable = true
            isFocusable = true
            setOnClickListener { finishStudy() }
        }
        pauseButton = TextView(this).apply {
            text = "일시 정지"
            textSize = 15f
            setTextColor(android.graphics.Color.WHITE)
            typeface = Ui.textTypeface(this@StudyActivity)
            gravity = Gravity.CENTER
            background = Ui.rounded(0x66000000, dp(999), 0x55FFFFFF, 1)
            isClickable = true
            isFocusable = true
            setOnClickListener { pauseStudy() }
        }
        root.addView(
            pauseButton,
            FrameLayout.LayoutParams(dp(132), dp(44), Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = dp(24)
                bottomMargin = dp(36)
            }
        )
        root.addView(
            endButton,
            FrameLayout.LayoutParams(dp(132), dp(44), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(36)
            }
        )
        pauseOverlay = buildPauseOverlay()
        root.addView(pauseOverlay)
        pauseOverlay.bringToFront()
        endButton.bringToFront()
        pauseButton.bringToFront()
        playBackgroundRoomVideo()
        return root
    }

    private fun buildPauseOverlay(): FrameLayout {
        return FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(0xAA000000.toInt())
            isClickable = true
            isFocusable = true
            addView(TextView(this@StudyActivity).apply {
                text = "▶\n재개"
                textSize = 24f
                gravity = Gravity.CENTER
                setTextColor(android.graphics.Color.WHITE)
                typeface = Ui.displayTypeface(this@StudyActivity)
                background = Ui.rounded(0xCC0066CC.toInt(), dp(999), 0x66FFFFFF, 1)
                setOnClickListener { resumeStudy() }
            }, FrameLayout.LayoutParams(dp(132), dp(132), Gravity.CENTER))
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
    }

    private fun playBackgroundRoomVideo() {
        playVideo(VideoRequest(repo.roomVideoUri(), loop = true, kind = VideoKind.ROOM))
    }

    private fun playWardenVideo() {
        playVideo(VideoRequest(repo.randomWardenVideoUri(), loop = false, kind = VideoKind.WARDEN))
    }

    private fun playVideo(request: VideoRequest) {
        if (activityDestroyed) return
        val activeRequest = request.copy(version = ++videoRequestVersion)
        pendingVideo = activeRequest
        if (backgroundVideoView.isAvailable) {
            startTextureVideo(activeRequest)
        }
    }

    private fun startTextureVideo(request: VideoRequest) {
        if (!isActiveVideoRequest(request)) return
        val surface = videoSurface ?: backgroundVideoView.surfaceTexture?.let { Surface(it).also { created ->
            videoSurface = created
        } } ?: return
        runCatching {
            videoPlayer?.release()
            videoPlayer = MediaPlayer().apply {
                setDataSource(this@StudyActivity, request.uri)
                setSurface(surface)
                isLooping = request.loop
                setOnPreparedListener {
                    if (!isActiveVideoRequest(request)) {
                        runCatching { it.release() }
                        return@setOnPreparedListener
                    }
                    configureVideoTransform(it.videoWidth, it.videoHeight)
                    it.start()
                }
                setOnErrorListener { _, _, _ ->
                    backgroundVideoView.post { handleVideoFailure(request) }
                    true
                }
                prepareAsync()
            }
        }.onFailure {
            if (isActiveVideoRequest(request)) {
                videoPlayer?.release()
                videoPlayer = null
            }
            handleVideoFailure(request)
        }
    }

    private fun handleVideoFailure(request: VideoRequest) {
        if (!isActiveVideoRequest(request)) return
        if (!request.allowFallback) return
        videoPlayer?.release()
        videoPlayer = null
        when (request.kind) {
            VideoKind.ROOM -> {
                repo.clearRoomVideo()
                playVideo(VideoRequest(repo.roomVideoUri(), loop = true, kind = VideoKind.ROOM, allowFallback = false))
            }
            VideoKind.WARDEN -> {
                repo.clearWardenVideo()
                playVideo(VideoRequest(repo.randomWardenVideoUri(), loop = false, kind = VideoKind.WARDEN, allowFallback = false))
            }
        }
    }

    private fun isActiveVideoRequest(request: VideoRequest): Boolean =
        !activityDestroyed && pendingVideo?.version == request.version

    private fun configureVideoTransform(videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || backgroundVideoView.width <= 0 || backgroundVideoView.height <= 0) return
        val viewWidth = backgroundVideoView.width.toFloat()
        val viewHeight = backgroundVideoView.height.toFloat()
        val scale = maxOf(viewWidth / videoWidth, viewHeight / videoHeight)
        val scaledWidth = videoWidth * scale
        val scaledHeight = videoHeight * scale
        val scaleX = scaledWidth / viewWidth
        val scaleY = scaledHeight / viewHeight
        val dx = (viewWidth - scaledWidth) / 2f
        val dy = (viewHeight - scaledHeight) / 2f
        backgroundVideoView.setTransform(Matrix().apply {
            setScale(scaleX, scaleY)
            postTranslate(dx, dy)
        })
    }

    private fun startTimer() {
        timerJob = lifecycleScope.launch {
            while (isActive) {
                timerText.text = StudyCalculator.formatDuration(activeElapsedMs(System.currentTimeMillis()))
                delay(1000)
            }
        }
    }

    private fun activeElapsedMs(now: Long): Long {
        return StudyCalculator.activeElapsedMs(accumulatedActiveMs, activeStartedAt, now, paused)
    }

    private fun pauseStudy() {
        if (paused || finishingStudy || activityDestroyed) return
        val now = System.currentTimeMillis()
        accumulatedActiveMs = activeElapsedMs(now)
        tracker.snapshot(now)
        paused = true
        warningActive = false
        warningCountdownJob?.cancel()
        warningCountdownJob = null
        patrolJob?.cancel()
        warningText.animate().cancel()
        countdownText.animate().cancel()
        warningText.alpha = 0f
        countdownText.alpha = 0f
        countdownText.text = ""
        statusText.text = "현재 상태: 일시 정지"
        faceText.text = "얼굴 감지: 일시 정지 중"
        pauseOverlay.visibility = View.VISIBLE
        pauseOverlay.bringToFront()
        runCatching { videoPlayer?.pause() }
        repo.updateActiveStudy(sessionId, accumulatedActiveMs, paused = true)
    }

    private fun resumeStudy() {
        if (!paused || finishingStudy || activityDestroyed) return
        paused = false
        activeStartedAt = System.currentTimeMillis()
        pauseOverlay.visibility = View.GONE
        statusText.text = if (cameraMode) "현재 상태: 카메라 감시 중" else "현재 상태: 일반 타이머 + 순찰 모드"
        faceText.text = if (cameraMode) "얼굴 감지: 확인 중" else "순찰 모드: 대기 중"
        runCatching { videoPlayer?.start() }
        if (!cameraMode) startPatrolMode()
        repo.updateActiveStudy(sessionId, activeElapsedMs(System.currentTimeMillis()), paused = false)
    }

    private fun startPresenceUpdates() {
        presenceJob?.cancel()
        presenceJob = lifecycleScope.launch {
            while (isActive) {
                repo.updateActiveStudy(sessionId, activeElapsedMs(System.currentTimeMillis()), paused)
                delay(PRESENCE_REFRESH_MS)
            }
        }
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun startCamera() {
        if (activityDestroyed) return
        statusText.text = "현재 상태: 카메라 감시 중"
        faceDetector?.close()
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
        )
        faceDetector = detector
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (activityDestroyed) return@addListener
            runCatching {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    runCatching {
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        detector.process(image)
                            .addOnSuccessListener { faces ->
                                if (activityDestroyed) return@addOnSuccessListener
                                val event = classifier.classify(faces)
                                handleFocusEvent(event)
                            }
                            .addOnFailureListener {
                                if (!activityDestroyed) handleFocusEvent(FocusEventType.FACE_MISSING)
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    }.onFailure {
                        imageProxy.close()
                        if (!activityDestroyed) handleFocusEvent(FocusEventType.FACE_MISSING)
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    analysis
                )
            }.onFailure {
                if (activityDestroyed) return@onFailure
                startPatrolMode()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startPatrolMode() {
        if (activityDestroyed || paused) return
        cameraMode = false
        statusText.text = "현재 상태: 일반 타이머 + 순찰 모드"
        faceText.text = "얼굴 감지: 카메라 권한 없음"
        patrolJob?.cancel()
        patrolJob = lifecycleScope.launch {
            while (isActive) {
                delay(patrolScheduler.nextDelayMs())
                handleFocusEvent(FocusEventType.PATROL)
            }
        }
    }

    private fun handleFocusEvent(event: FocusEventType) {
        if (activityDestroyed || finishingStudy || paused) return
        runOnUiThread {
            if (activityDestroyed || finishingStudy || paused) return@runOnUiThread
            val now = System.currentTimeMillis()
            val stableEvent = stableFocusEvent(event, now)
            if (warningActive && stableEvent == FocusEventType.FOCUSED) {
                dismissWarning()
                tracker.update(stableEvent, now)
                updateCounterText()
                statusText.text = "현재 상태: 집중 중"
                faceText.text = if (cameraMode) "얼굴 감지: 정상" else "순찰 모드: 대기 중"
                return@runOnUiThread
            }
            if (warningActive) return@runOnUiThread
            statusText.text = "현재 상태: ${stableEvent.label}"
            faceText.text = if (cameraMode) "얼굴 감지: ${stableEvent.label}" else "순찰 모드: 대기 중"
            if (tracker.update(stableEvent, now)) {
                updateCounterText()
                showWardenWarning(stableEvent)
            } else {
                updateCounterText()
            }
        }
    }

    private fun stableFocusEvent(event: FocusEventType, now: Long): FocusEventType {
        if (event != FocusEventType.SLEEPY) {
            sleepyStartedAt = -1L
            return event
        }
        if (sleepyStartedAt < 0L) sleepyStartedAt = now
        return if (now - sleepyStartedAt >= SLEEPY_CONFIRM_MS) {
            FocusEventType.SLEEPY
        } else {
            FocusEventType.FOCUSED
        }
    }

    private fun updateCounterText() {
        val counters = tracker.counters
        counterText.text = "이탈 ${counters.faceMissingCount}회 · 졸림 ${counters.sleepyCount}회 · 경고 ${counters.warningCount}회"
    }

    private fun showWardenWarning(event: FocusEventType) {
        vibrate()
        recordWarningEvent(event)
        warningActive = true
        warningText.text = if (event == FocusEventType.PATROL) "감시관이 순찰 중입니다" else "집중 이탈이 감지되었습니다"
        countdownText.text = "15"
        animateWarningOverlay(show = true)
        playWardenVideo()
        warningCountdownJob?.cancel()
        warningCountdownJob = lifecycleScope.launch {
            for (remaining in WARNING_COUNTDOWN_SECONDS downTo 1) {
                countdownText.text = remaining.toString()
                delay(1000)
                if (!warningActive) return@launch
            }
            if (cameraMode) {
                finishStudy()
            } else {
                dismissWarning()
            }
        }
    }

    private fun animateWarningOverlay(show: Boolean) {
        if (show) {
            warningText.alpha = 0f
            warningText.translationY = -dp(18).toFloat()
            countdownText.alpha = 0f
            countdownText.translationY = dp(22).toFloat()
            warningText.animate().alpha(1f).translationY(0f).setDuration(700).start()
            countdownText.animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(700).start()
        } else {
            warningText.animate().alpha(0f).translationY(-dp(18).toFloat()).setDuration(500).start()
            countdownText.animate().alpha(0f).translationY(dp(22).toFloat()).setDuration(500).start()
        }
    }

    private fun dismissWarning() {
        warningActive = false
        warningCountdownJob?.cancel()
        warningCountdownJob = null
        countdownText.text = ""
        animateWarningOverlay(show = false)
        playBackgroundRoomVideo()
    }

    private fun maybeEnableDnd() {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.isNotificationPolicyAccessGranted) {
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else {
                statusText.text = "현재 상태: 방해금지 권한 없음"
            }
        }
    }

    private fun vibrate() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(250)
            }
        }
    }

    private fun finishStudy() {
        if (finishingStudy) return
        val endedAt = System.currentTimeMillis()
        val finalActiveMs = activeElapsedMs(endedAt)
        finishingStudy = true
        endButton.isEnabled = false
        endButton.text = "저장 중"
        statusText.text = "현재 상태: 공부 기록 저장 중"
        timerJob?.cancel()
        patrolJob?.cancel()
        warningCountdownJob?.cancel()
        presenceJob?.cancel()
        warningCountdownJob = null
        warningActive = false
        accumulatedActiveMs = finalActiveMs
        paused = true
        timerText.text = StudyCalculator.formatDuration(accumulatedActiveMs)
        pauseOverlay.visibility = View.GONE
        warningText.animate().cancel()
        countdownText.animate().cancel()
        warningText.alpha = 0f
        countdownText.alpha = 0f
        countdownText.text = ""
        val counters = tracker.snapshot(endedAt)
        val total = accumulatedActiveMs
        val score = StudyCalculator.focusScore(
            FocusPenalty(
                faceMissingCount = counters.faceMissingCount,
                sleepyCount = counters.sleepyCount,
                headAwayCount = counters.headAwayCount,
                warningCount = counters.warningCount,
                continuousFocusBonus = if (counters.warningCount == 0) 5 else 0
            )
        )
        // The active distraction already includes the countdown interval at snapshot time.
        val pure = StudyCalculator.pureFocusTime(total, counters.distractionMs, 0L)
        lifecycleScope.launch {
            val saved = runCatching {
                val user = withContext(NonCancellable) { repo.currentUser() }
                Ui.showTopSyncNotice(this@StudyActivity, "공부 기록을 외부 저장소와 동기화 중입니다.")
                withContext(NonCancellable) {
                    repo.saveSession(
                        StudySessionEntity(
                            sessionId = sessionId,
                            userId = user.userId,
                            startTime = startedAt,
                            endTime = endedAt,
                            totalTimeMs = total,
                            pureFocusTimeMs = pure,
                            focusScore = score,
                            warningCount = counters.warningCount,
                            faceMissingCount = counters.faceMissingCount,
                            sleepyCount = counters.sleepyCount,
                            headAwayCount = counters.headAwayCount
                        )
                    )
                }
                repo.clearActiveStudy()
            }.isSuccess
            if (!saved) {
                if (!activityDestroyed) {
                    finishingStudy = false
                    endButton.isEnabled = true
                    endButton.text = "다시 저장"
                    statusText.text = "현재 상태: 저장 실패. 다시 시도하세요"
                }
                return@launch
            }
            if (activityDestroyed) return@launch
            startActivity(Intent(this@StudyActivity, ResultActivity::class.java).apply {
                putExtra("SESSION_ID", sessionId)
                putExtra("PURE_FOCUS_TIME", pure)
                putExtra("FOCUS_SCORE", score)
                putExtra("WARNING_COUNT", counters.warningCount)
            })
            finish()
        }
    }

    private fun recordWarningEvent(event: FocusEventType) {
        val now = System.currentTimeMillis()
        lifecycleScope.launch {
            runCatching {
                repo.saveEvent(
                    DistractionEventEntity(
                        eventId = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        eventType = event.label,
                        startTime = now,
                        endTime = now + WARNING_COUNTDOWN_MS,
                        durationMs = WARNING_COUNTDOWN_MS
                    )
                )
            }
        }
    }

    override fun onDestroy() {
        activityDestroyed = true
        super.onDestroy()
        timerJob?.cancel()
        patrolJob?.cancel()
        warningCountdownJob?.cancel()
        presenceJob?.cancel()
        if (!finishingStudy) {
            repo.clearActiveStudy()
        }
        videoPlayer?.release()
        videoPlayer = null
        videoSurface?.release()
        videoSurface = null
        faceDetector?.close()
        faceDetector = null
        classifier.close()
        cameraExecutor.shutdown()
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.isNotificationPolicyAccessGranted) {
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
        }
    }

    companion object {
        private const val WARNING_COUNTDOWN_SECONDS = 15
        private const val WARNING_COUNTDOWN_MS = WARNING_COUNTDOWN_SECONDS * 1000L
        private const val PRESENCE_REFRESH_MS = 60_000L
        private const val SLEEPY_CONFIRM_MS = 2_000L
    }

    private enum class VideoKind {
        ROOM,
        WARDEN
    }

    private data class VideoRequest(
        val uri: Uri,
        val loop: Boolean,
        val kind: VideoKind,
        val allowFallback: Boolean = true,
        val version: Int = 0
    )
}
