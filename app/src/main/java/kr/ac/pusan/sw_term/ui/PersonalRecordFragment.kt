package kr.ac.pusan.sw_term.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.StudySessionEntity
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class PersonalRecordFragment : Fragment() {
    private lateinit var root: LinearLayout
    private var loadJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        root = Ui.root(requireContext())
        renderLoading()
        return root
    }

    override fun onResume() {
        super.onResume()
        loadRecords()
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        super.onDestroyView()
    }

    private fun loadRecords() {
        if (!::root.isInitialized) return
        renderLoading()
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val repo = AppRepository.get(requireContext())
            val summary = repo.todaySummary()
            val sessions = repo.recentSessions()
            renderRecords(summary, sessions)
        }
    }

    private fun renderLoading() {
        if (!::root.isInitialized) return
        val context = requireContext()
        root.removeAllViews()
        root.addView(Ui.title(context, "개인 기록"))
        root.addView(Ui.subtitle(context, "오늘의 순공과 최근 기록을 확인합니다."))
        root.addView(Ui.skeleton(context, 76))
        root.addView(Ui.spacer(context, 16))
        repeat(3) { root.addView(Ui.skeleton(context, 62)) }
    }

    private fun renderRecords(summary: Pair<Long, Int>, sessions: List<StudySessionEntity>) {
        if (!isAdded) return
        val context = requireContext()
        root.removeAllViews()
        root.addView(Ui.title(context, "개인 기록"))
        root.addView(Ui.subtitle(context, "오늘의 순공과 최근 기록을 확인합니다."))
        root.addView(
            Ui.stat(
                context,
                "오늘 기록",
                "${StudyCalculator.formatDuration(summary.first)} · ${summary.second}점"
            )
        )
        root.addView(Ui.spacer(context, 16))
        root.addView(Ui.label(context, "최근 공부 세션 ${sessions.size}개"))
        root.addView(Ui.spacer(context, 10))
        if (sessions.isEmpty()) {
            root.addView(Ui.subtitle(context, "저장된 공부 기록이 없습니다."))
        } else {
            root.addView(RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = RecordAdapter().apply { submit(sessions) }
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            })
        }
    }
}
