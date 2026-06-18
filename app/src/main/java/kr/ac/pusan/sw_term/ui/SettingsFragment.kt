package kr.ac.pusan.sw_term.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import kr.ac.pusan.sw_term.data.AppRepository

class SettingsFragment : Fragment() {
    private lateinit var repo: AppRepository
    private lateinit var root: LinearLayout
    private lateinit var roomVideoStatus: TextView
    private lateinit var wardenVideoStatus: TextView
    private lateinit var dndStatus: TextView
    private var previewTarget: PreviewTarget = PreviewTarget.ROOM
    private var previewView: VideoView? = null

    private val openRoomVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val persisted = runCatching {
                requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            if (persisted) {
                repo.saveRoomVideo(uri)
                roomVideoStatus.text = compactUri(uri)
            } else {
                roomVideoStatus.text = "영상 권한 유지 실패. 다시 선택하세요."
            }
        }
    }

    private val openWardenVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val persisted = runCatching {
                requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            if (persisted) {
                repo.saveWardenVideo(uri)
                wardenVideoStatus.text = compactUri(uri)
            } else {
                wardenVideoStatus.text = "영상 권한 유지 실패. 다시 선택하세요."
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        repo = AppRepository.get(requireContext())
        val (scroll, content) = Ui.scrollRoot(requireContext())
        root = content
        root.addView(Ui.title(requireContext(), "설정"))
        root.addView(Ui.subtitle(requireContext(), "집중 중 방 배경 영상과 감시관 등장 영상을 따로 설정합니다."))
        root.addView(sectionTitle("영상 소스"))
        root.addView(videoSection())
        root.addView(Ui.spacer(requireContext(), 18))
        root.addView(sectionTitle("미리보기 대상"))
        root.addView(previewSection())
        root.addView(Ui.spacer(requireContext(), 18))
        root.addView(sectionTitle("시스템 연동"))
        root.addView(systemSection())
        return scroll
    }

    private fun sectionTitle(text: String): TextView = Ui.label(requireContext(), text).apply {
        setPadding(0, requireContext().dp(8), 0, requireContext().dp(8))
    }

    private fun videoSection(): LinearLayout {
        val section = settingsSection()
        roomVideoStatus = Ui.label(requireContext(), repo.customRoomVideoUri()?.let { compactUri(it) } ?: "기본 방 배경 영상 적용됨")
        wardenVideoStatus = Ui.label(requireContext(), repo.wardenVideoUri()?.let { compactUri(it) } ?: "기본 감시관 영상 2개 랜덤 적용됨")
        section.addView(settingsRow("방 배경 영상", roomVideoStatus, "›") {
            openRoomVideo.launch(arrayOf("video/mp4"))
        })
        section.addView(hairline())
        section.addView(settingsRow("감시관 등장 영상", wardenVideoStatus, "›") {
            openWardenVideo.launch(arrayOf("video/mp4"))
        })
        return section
    }

    private fun previewSection(): LinearLayout {
        val section = settingsSection()
        val roomRadio = radioRow("방 배경 미리보기", PreviewTarget.ROOM)
        val wardenRadio = radioRow("감시관 등장 미리보기", PreviewTarget.WARDEN)
        section.addView(roomRadio)
        section.addView(hairline())
        section.addView(wardenRadio)
        section.addView(hairline())
        section.addView(settingsRow("선택한 영상 재생", Ui.label(requireContext(), "라디오 선택 후 탭"), "▶") {
            when (previewTarget) {
                PreviewTarget.ROOM -> previewVideo(repo.roomVideoUri(), "방 배경 mp4를 먼저 선택하세요.")
                PreviewTarget.WARDEN -> previewVideo(repo.randomWardenVideoUri(), "감시관 등장 mp4를 먼저 선택하세요.")
            }
        })
        return section
    }

    private fun systemSection(): LinearLayout {
        val section = settingsSection()
        dndStatus = Ui.label(requireContext(), dndStatusText())
        section.addView(switchRow("방해금지 권한", dndStatus) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        })
        section.addView(hairline())
        section.addView(settingsRow("결과 공유 테스트", Ui.label(requireContext(), "외부 앱 연동 확인"), "↗") {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "순공 교도소에서 공부 기록을 관리하고 있습니다.")
            }
            startActivity(Intent.createChooser(share, "외부 앱 공유 테스트"))
        })
        return section
    }

    private fun settingsSection(): LinearLayout = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.surface(requireContext())
    }

    private fun settingsRow(title: String, subtitle: TextView, trailing: String, action: () -> Unit): LinearLayout {
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(requireContext().dp(18), requireContext().dp(14), requireContext().dp(16), requireContext().dp(14))
            setOnClickListener { action() }
            addView(LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(requireContext()).apply {
                    text = title
                    textSize = 17f
                    setTextColor(Ui.INK)
                    typeface = Ui.textTypeface(requireContext())
                })
                addView(subtitle)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            addView(TextView(requireContext()).apply {
                text = trailing
                textSize = 20f
                setTextColor(Ui.MUTED)
                typeface = Ui.textTypeface(requireContext())
            })
        }
    }

    private fun radioRow(title: String, target: PreviewTarget): LinearLayout {
        val radio = RadioButton(requireContext()).apply {
            isChecked = previewTarget == target
            buttonTintList = android.content.res.ColorStateList.valueOf(Ui.PRIMARY)
        }
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(requireContext().dp(18), requireContext().dp(14), requireContext().dp(16), requireContext().dp(14))
            setOnClickListener {
                previewTarget = target
                rebuild()
            }
            addView(TextView(requireContext()).apply {
                text = title
                textSize = 17f
                setTextColor(Ui.INK)
                typeface = Ui.textTypeface(requireContext())
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            addView(radio)
        }
    }

    private fun switchRow(title: String, subtitle: TextView, action: () -> Unit): LinearLayout {
        val sw = Switch(requireContext()).apply {
            isChecked = hasDndPermission()
            setOnClickListener { action() }
        }
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(requireContext().dp(18), requireContext().dp(14), requireContext().dp(16), requireContext().dp(14))
            setOnClickListener { action() }
            addView(LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(requireContext()).apply {
                    text = title
                    textSize = 17f
                    setTextColor(Ui.INK)
                    typeface = Ui.textTypeface(requireContext())
                })
                addView(subtitle)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            addView(sw)
        }
    }

    private fun hairline(): View = View(requireContext()).apply {
        setBackgroundColor(Ui.HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(-1, 1).apply {
            leftMargin = requireContext().dp(18)
        }
    }

    private fun rebuild() {
        root.removeAllViews()
        root.addView(Ui.title(requireContext(), "설정"))
        root.addView(Ui.subtitle(requireContext(), "집중 중 방 배경 영상과 감시관 등장 영상을 따로 설정합니다."))
        root.addView(sectionTitle("영상 소스"))
        root.addView(videoSection())
        root.addView(Ui.spacer(requireContext(), 18))
        root.addView(sectionTitle("미리보기 대상"))
        root.addView(previewSection())
        root.addView(Ui.spacer(requireContext(), 18))
        root.addView(sectionTitle("시스템 연동"))
        root.addView(systemSection())
    }

    private fun updatePermissionStatus() {
        dndStatus.text = dndStatusText()
    }

    private fun dndStatusText(): String =
        if (hasDndPermission()) "허용됨" else "권한 설정 필요"

    private fun hasDndPermission(): Boolean =
        requireContext().getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    private fun previewVideo(uri: Uri?, missingMessage: String) {
        if (uri == null) {
            wardenVideoStatus.text = missingMessage
            return
        }
        previewView?.let { root.removeView(it) }
        val preview = VideoView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(-1, requireContext().dp(240))
            setVideoURI(uri)
            setOnPreparedListener {
                it.isLooping = false
                start()
            }
            setOnErrorListener { _, _, _ ->
                dndStatus.text = "mp4 미리보기 실패: 다른 파일을 선택하세요."
                true
            }
        }
        root.addView(Ui.spacer(requireContext(), 12))
        root.addView(preview)
        previewView = preview
    }

    private fun compactUri(uri: Uri): String = uri.lastPathSegment ?: uri.toString()

    private enum class PreviewTarget {
        ROOM,
        WARDEN
    }
}
