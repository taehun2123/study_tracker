package kr.ac.pusan.sw_term

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp

class SettingActivity : AppCompatActivity() {
    private val repo by lazy { AppRepository.get(this) }
    private lateinit var videoStatus: TextView
    private val openVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            repo.saveWardenVideo(uri)
            videoStatus.text = "감시관 mp4 선택됨: $uri"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, root) = Ui.scrollRoot(this)
        root.addView(Ui.title(this, "설정"))
        root.addView(Ui.subtitle(this, "감시관 영상과 시스템 연동을 설정합니다."))
        videoStatus = Ui.label(this, repo.wardenVideoUri()?.let { "감시관 mp4 선택됨: $it" } ?: "감시관 mp4 미선택")
        root.addView(videoStatus)
        root.addView(Ui.spacer(this, 12))
        root.addView(Ui.button(this, "감시관 mp4 선택").apply {
            setOnClickListener { openVideo.launch(arrayOf("video/mp4")) }
        })
        root.addView(Ui.spacer(this, 10))
        root.addView(Ui.button(this, "감시관 mp4 미리보기").apply {
            setOnClickListener { previewVideo(root) }
        })
        root.addView(Ui.spacer(this, 10))
        root.addView(Ui.button(this, "결과 공유 기능 테스트").apply {
            setOnClickListener {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "순공 교도소에서 공부 기록을 관리하고 있습니다.")
                }
                startActivity(Intent.createChooser(share, "외부 앱 공유 테스트"))
            }
        })
        root.addView(Ui.spacer(this, 10))
        root.addView(Ui.button(this, "방해금지 권한 설정").apply {
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        })
        root.addView(Ui.spacer(this, 10))
        root.addView(Ui.button(this, "권한 상태 확인").apply {
            setOnClickListener {
                val manager = getSystemService(NotificationManager::class.java)
                videoStatus.text = if (manager.isNotificationPolicyAccessGranted) {
                    "방해금지 권한 허용됨"
                } else {
                    "방해금지 권한 없음: 앱 내부 집중 모드로 동작"
                }
            }
        })
        setContentView(scroll)
    }

    private fun previewVideo(root: android.widget.LinearLayout) {
        val uri = repo.wardenVideoUri()
        if (uri == null) {
            videoStatus.text = "감시관 mp4를 먼저 선택하세요."
            return
        }
        val preview = VideoView(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, dp(240))
            setVideoURI(uri)
            setOnPreparedListener {
                it.isLooping = false
                start()
            }
            setOnErrorListener { _, _, _ ->
                videoStatus.text = "mp4 미리보기 실패: 다른 파일을 선택하세요."
                true
            }
        }
        root.addView(Ui.spacer(this, 12))
        root.addView(preview)
    }
}
