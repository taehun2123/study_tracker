package kr.ac.pusan.sw_term.ui

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import kr.ac.pusan.sw_term.data.ActiveStudyItem
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.GroupEntity
import kr.ac.pusan.sw_term.data.RankingItem
import kr.ac.pusan.sw_term.data.RankingPeriod
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RankingFragment : Fragment() {
    private lateinit var root: LinearLayout
    private var refreshJob: Job? = null
    private var selectedPeriod = RankingPeriod.TODAY

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val (scroll, content) = Ui.scrollRoot(requireContext())
        root = content
        renderLoading()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        startRefresh()
    }

    override fun onPause() {
        refreshJob?.cancel()
        refreshJob = null
        super.onPause()
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        refreshJob = null
        super.onDestroyView()
    }

    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            var firstLoad = true
            while (isActive) {
                loadGroup(showLoading = firstLoad)
                firstLoad = false
                delay(GROUP_REFRESH_MS)
            }
        }
    }

    private suspend fun loadGroup(showLoading: Boolean) {
        if (showLoading) renderLoading()
        val repo = AppRepository.get(requireContext())
        val group = repo.currentGroup()
        if (!isAdded) return
        if (group == null) {
            renderNoGroup()
            return
        }
        val activeMembers = runCatching { repo.activeStudyMembers() }.getOrDefault(emptyList())
        val rankings = runCatching { repo.rankings(selectedPeriod) }.getOrDefault(emptyList())
        renderGroup(group, activeMembers, rankings)
    }

    private fun renderLoading() {
        if (!::root.isInitialized) return
        val context = requireContext()
        root.removeAllViews()
        root.addView(Ui.title(context, "조직"))
        root.addView(Ui.subtitle(context, "같은 조직 구성원의 순공 현황과 랭킹을 확인합니다."))
        root.addView(Ui.skeleton(context, 104))
        root.addView(Ui.spacer(context, 16))
        repeat(3) { root.addView(Ui.skeleton(context, 64)) }
    }

    private fun renderNoGroup() {
        if (!isAdded) return
        val context = requireContext()
        root.removeAllViews()
        root.addView(Ui.title(context, "조직"))
        root.addView(Ui.subtitle(context, "초대 코드로 기존 조직에 참여하거나 새 조직을 만들 수 있습니다."))
        val inviteInput = EditText(context).apply {
            hint = "초대 코드"
            setSingleLine(true)
            setTextColor(Ui.INK)
            typeface = Ui.textTypeface(context)
            background = Ui.surface(context)
            setPadding(context.dp(18))
        }
        val joinStatus = LinearLayout(context).apply {
            visibility = View.GONE
            addView(Ui.loadingRow(context, "조직에 참여하는 중입니다."))
        }
        val joinButton = Ui.button(context, "조직 참여")
        joinButton.setOnClickListener {
            joinButton.isEnabled = false
            inviteInput.isEnabled = false
            joinStatus.visibility = View.VISIBLE
            viewLifecycleOwner.lifecycleScope.launch {
                val result = runCatching {
                    AppRepository.get(context).joinGroup(inviteInput.text.toString())
                }
                joinButton.isEnabled = true
                inviteInput.isEnabled = true
                joinStatus.visibility = View.GONE
                if (result.isSuccess) {
                    loadGroup(showLoading = true)
                } else {
                    Toast.makeText(
                        context,
                        result.exceptionOrNull()?.message ?: "조직 참여에 실패했습니다.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        val nameInput = EditText(context).apply {
            hint = "조직 이름"
            setSingleLine(true)
            setTextColor(Ui.INK)
            typeface = Ui.textTypeface(context)
            background = Ui.surface(context)
            setPadding(context.dp(18))
        }
        val status = LinearLayout(context).apply {
            visibility = View.GONE
            addView(Ui.loadingRow(context, "조직을 만드는 중입니다."))
        }
        val button = Ui.button(context, "조직 만들기")
        button.setOnClickListener {
            button.isEnabled = false
            nameInput.isEnabled = false
            status.visibility = View.VISIBLE
            viewLifecycleOwner.lifecycleScope.launch {
                val result = runCatching {
                    AppRepository.get(context).createGroup(nameInput.text.toString())
                }
                button.isEnabled = true
                nameInput.isEnabled = true
                status.visibility = View.GONE
                if (result.isSuccess) {
                    loadGroup(showLoading = true)
                } else {
                    Toast.makeText(
                        context,
                        result.exceptionOrNull()?.message ?: "조직 생성에 실패했습니다.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        root.addView(sectionTitle("초대 코드로 참여"))
        root.addView(inviteInput, LinearLayout.LayoutParams(-1, context.dp(56)))
        root.addView(Ui.spacer(context, 12))
        root.addView(joinButton)
        root.addView(Ui.spacer(context, 12))
        root.addView(joinStatus)
        root.addView(Ui.spacer(context, 24))
        root.addView(sectionTitle("새 조직 만들기"))
        root.addView(nameInput, LinearLayout.LayoutParams(-1, context.dp(56)))
        root.addView(Ui.spacer(context, 14))
        root.addView(button)
        root.addView(Ui.spacer(context, 14))
        root.addView(status)
    }

    private fun sectionTitle(title: String): TextView =
        TextView(requireContext()).apply {
            text = title
            textSize = 17f
            setTextColor(Ui.INK)
            typeface = Ui.displayTypeface(requireContext())
            setPadding(0, requireContext().dp(12), 0, requireContext().dp(10))
        }

    private fun renderGroup(group: GroupEntity, activeMembers: List<ActiveStudyItem>, rankings: List<RankingItem>) {
        if (!isAdded) return
        val context = requireContext()
        root.removeAllViews()
        root.addView(Ui.title(context, group.groupName))
        root.addView(Ui.subtitle(context, "초대 코드 ${group.inviteCode} · 1분마다 순공 현황을 갱신합니다."))
        root.addView(leaveGroupButton(group.groupName))
        root.addView(Ui.spacer(context, 18))
        root.addView(activeSection(activeMembers))
        root.addView(Ui.spacer(context, 18))
        root.addView(Ui.label(context, "조직 랭킹"))
        root.addView(Ui.spacer(context, 10))
        root.addView(periodTabs())
        root.addView(Ui.spacer(context, 12))
        root.addView(rankingSection(rankings))
        }

    private fun leaveGroupButton(groupName: String): MaterialButton =
        Ui.ghostButton(requireContext(), "조직 탈퇴").apply {
            setTextColor(0xFFD32F2F.toInt())
            background = Ui.pillSurface(requireContext(), Color.TRANSPARENT, Ui.HAIRLINE)
            setOnClickListener {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("조직 탈퇴")
                    .setMessage("$groupName 조직에서 탈퇴하시겠습니까?\n내 로컬 공부 기록은 삭제되지 않습니다.")
                    .setNegativeButton("취소", null)
                    .setPositiveButton("탈퇴") { _, _ ->
                        isEnabled = false
                        viewLifecycleOwner.lifecycleScope.launch {
                            runCatching {
                                AppRepository.get(requireContext()).leaveGroup()
                            }.onFailure {
                                Toast.makeText(requireContext(), "조직 탈퇴에 실패했습니다.", Toast.LENGTH_LONG).show()
                            }
                            loadGroup(showLoading = true)
                        }
                    }
                    .show()
            }
        }

    private fun activeSection(activeMembers: List<ActiveStudyItem>): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(requireContext().dp(18))
            background = Ui.rounded(Ui.CANVAS, requireContext().dp(22), Ui.HAIRLINE, 1)
            addView(TextView(requireContext()).apply {
                text = "현재 순공중"
                textSize = 20f
                setTextColor(Ui.INK)
                typeface = Ui.displayTypeface(requireContext())
            })
            addView(Ui.spacer(requireContext(), 10))
            if (activeMembers.isEmpty()) {
                addView(Ui.label(requireContext(), "지금 순공중인 조직원이 없습니다."))
            } else {
                activeMembers.forEachIndexed { index, item ->
                    if (index > 0) addView(hairline())
                    addView(activeRow(item))
                }
            }
        }

    private fun activeRow(item: ActiveStudyItem): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, requireContext().dp(10), 0, requireContext().dp(10))
            addView(TextView(requireContext()).apply {
                text = item.nickname
                textSize = 17f
                setTextColor(Ui.INK)
                typeface = Ui.textTypeface(requireContext())
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            addView(TextView(requireContext()).apply {
                text = StudyCalculator.formatDuration(item.activeStudyTimeMs)
                textSize = 17f
                setTextColor(Ui.PRIMARY)
                typeface = Ui.displayTypeface(requireContext())
            })
        }

    private fun periodTabs(): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(periodButton("오늘", RankingPeriod.TODAY), LinearLayout.LayoutParams(0, requireContext().dp(42), 1f))
            addView(View(requireContext()), LinearLayout.LayoutParams(requireContext().dp(8), 1))
            addView(periodButton("이번 달", RankingPeriod.MONTH), LinearLayout.LayoutParams(0, requireContext().dp(42), 1f))
            addView(View(requireContext()), LinearLayout.LayoutParams(requireContext().dp(8), 1))
            addView(periodButton("전체", RankingPeriod.OVERALL), LinearLayout.LayoutParams(0, requireContext().dp(42), 1f))
        }

    private fun periodButton(title: String, period: RankingPeriod): MaterialButton =
        Ui.ghostButton(requireContext(), title).apply {
            val selected = selectedPeriod == period
            setTextColor(if (selected) Color.WHITE else Ui.PRIMARY)
            background = if (selected) {
                Ui.pillSurface(requireContext(), Ui.PRIMARY, Ui.PRIMARY)
            } else {
                Ui.pillSurface(requireContext(), Color.TRANSPARENT, Ui.HAIRLINE)
            }
            setOnClickListener {
                selectedPeriod = period
                viewLifecycleOwner.lifecycleScope.launch { loadGroup(showLoading = true) }
            }
        }

    private fun rankingSection(rankings: List<RankingItem>): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            if (rankings.isEmpty()) {
                addView(emptyRankingCard())
            } else {
                rankings.forEach { addView(rankingRow(it)) }
            }
        }

    private fun rankingRow(item: RankingItem): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(requireContext().dp(16))
            background = Ui.surface(requireContext())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = requireContext().dp(10)
            }
            addView(TextView(requireContext()).apply {
                text = "${item.rank}위"
                textSize = 19f
                setTextColor(Ui.PRIMARY)
                typeface = Ui.displayTypeface(requireContext())
                width = requireContext().dp(58)
            })
            addView(TextView(requireContext()).apply {
                text = "${item.nickname}\n${StudyCalculator.formatDuration(item.pureFocusTimeMs)} · 평균 ${item.focusScore}점"
                textSize = 15f
                setTextColor(Ui.INK)
                typeface = Ui.textTypeface(requireContext())
                setLineSpacing(0f, 1.25f)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
        }

    private fun emptyRankingCard(): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(requireContext().dp(18))
            background = Ui.surface(requireContext())
            addView(Ui.label(requireContext(), "선택한 기간에 표시할 조직 공부 기록이 없습니다."))
        }

    private fun hairline(): View = View(requireContext()).apply {
        setBackgroundColor(Ui.HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(-1, 1)
    }

    companion object {
        private const val GROUP_REFRESH_MS = 60_000L
    }
}
