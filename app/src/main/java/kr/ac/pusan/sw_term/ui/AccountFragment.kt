package kr.ac.pusan.sw_term.ui

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.GroupEntity
import kr.ac.pusan.sw_term.data.UserEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AccountFragment : Fragment() {
    private lateinit var repo: AppRepository
    private lateinit var root: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        repo = AppRepository.get(requireContext())
        val (scroll, content) = Ui.scrollRoot(requireContext())
        root = content
        renderLoading()
        loadAccount()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) loadAccount()
    }

    private fun loadAccount() {
        viewLifecycleOwner.lifecycleScope.launch {
            val user = repo.currentUser()
            val group = repo.currentGroup()
            if (!isAdded) return@launch
            renderAccount(user, group)
        }
    }

    private fun renderLoading() {
        root.removeAllViews()
        root.addView(Ui.title(requireContext(), "내 정보"))
        root.addView(Ui.subtitle(requireContext(), "현재 로그인된 계정 정보를 확인합니다."))
        root.addView(Ui.loadingRow(requireContext(), "계정 정보를 불러오는 중입니다."))
    }

    private fun renderAccount(user: UserEntity, group: GroupEntity?) {
        root.removeAllViews()
        root.addView(Ui.title(requireContext(), "내 정보"))
        root.addView(Ui.subtitle(requireContext(), "현재 로그인된 계정 정보를 확인합니다."))
        root.addView(profileCard(user))
        root.addView(Ui.spacer(requireContext(), 18))
        root.addView(infoSection(user, group))
    }

    private fun profileCard(user: UserEntity): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(requireContext().dp(22), requireContext().dp(20), requireContext().dp(22), requireContext().dp(20))
            background = Ui.rounded(Ui.CANVAS, requireContext().dp(24), Ui.HAIRLINE, 1)
            addView(initialBadge(user.nickname))
            addView(LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(requireContext().dp(16), 0, 0, 0)
                addView(TextView(requireContext()).apply {
                    text = user.nickname
                    textSize = 24f
                    setTextColor(Ui.INK)
                    typeface = Ui.displayTypeface(requireContext())
                    letterSpacing = -0.01f
                })
                addView(TextView(requireContext()).apply {
                    text = accountType()
                    textSize = 15f
                    setTextColor(Ui.MUTED)
                    typeface = Ui.textTypeface(requireContext())
                })
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
        }

    private fun initialBadge(nickname: String): TextView =
        TextView(requireContext()).apply {
            text = nickname.trim().take(1).ifBlank { "?" }
            textSize = 26f
            setTextColor(Ui.PRIMARY)
            gravity = Gravity.CENTER
            typeface = Ui.displayTypeface(requireContext())
            background = Ui.rounded(0xFFEAF3FF.toInt(), requireContext().dp(999), 0xFFD1E7FF.toInt(), 1)
            layoutParams = LinearLayout.LayoutParams(requireContext().dp(62), requireContext().dp(62))
        }

    private fun infoSection(user: UserEntity, group: GroupEntity?): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.surface(requireContext())
            addView(infoRow("계정 유형", accountType()))
            addView(hairline())
            addView(infoRow("닉네임", user.nickname))
            addView(hairline())
            addView(infoRow("사용자 ID", user.userId))
            addView(hairline())
            addView(infoRow("프로필 이미지", user.profileImage ?: "없음"))
            addView(hairline())
            addView(infoRow("조직", organizationText(group)))
            addView(hairline())
            addView(infoRow("가입/생성일", formatDate(user.createdAt)))
        }

    private fun infoRow(label: String, value: String): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(requireContext().dp(18), requireContext().dp(14), requireContext().dp(18), requireContext().dp(14))
            addView(Ui.label(requireContext(), label))
            addView(TextView(requireContext()).apply {
                text = value
                textSize = 17f
                setTextColor(Ui.INK)
                typeface = Ui.textTypeface(requireContext())
                setPadding(0, requireContext().dp(4), 0, 0)
                setLineSpacing(0f, 1.25f)
            })
        }

    private fun hairline(): View = View(requireContext()).apply {
        setBackgroundColor(Ui.HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(-1, 1).apply {
            leftMargin = requireContext().dp(18)
            rightMargin = requireContext().dp(18)
        }
    }

    private fun accountType(): String =
        "Google 계정"

    private fun organizationText(group: GroupEntity?): String =
        group?.groupName ?: "조직 없음"

    private fun formatDate(timeMillis: Long): String =
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(timeMillis))
}
