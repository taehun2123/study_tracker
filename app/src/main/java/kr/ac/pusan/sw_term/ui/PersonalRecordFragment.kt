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
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.launch

class PersonalRecordFragment : Fragment() {
    private lateinit var adapter: RecordAdapter
    private lateinit var todayTime: LinearLayout
    private lateinit var todayScore: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        adapter = RecordAdapter()
        return Ui.root(context).apply {
            addView(Ui.title(context, "개인 기록"))
            addView(Ui.subtitle(context, "오늘의 순공과 최근 기록을 확인합니다."))
            todayTime = Ui.stat(context, "오늘의 순공 시간", "00:00:00")
            todayScore = Ui.stat(context, "오늘의 집중 점수", "0점")
            addView(todayTime)
            addView(Ui.spacer(context, 10))
            addView(todayScore)
            addView(Ui.spacer(context, 18))
            addView(Ui.label(context, "최근 공부 기록"))
            addView(RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = this@PersonalRecordFragment.adapter
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            val repo = AppRepository.get(requireContext())
            val summary = repo.todaySummary()
            todayTime.removeAllViews()
            todayTime.addView(Ui.label(requireContext(), "오늘의 순공 시간"))
            todayTime.addView(android.widget.TextView(requireContext()).apply {
                text = StudyCalculator.formatDuration(summary.first)
                textSize = 24f
                setTextColor(Ui.INK)
                typeface = Ui.displayTypeface(requireContext())
            })
            todayScore.removeAllViews()
            todayScore.addView(Ui.label(requireContext(), "오늘의 집중 점수"))
            todayScore.addView(android.widget.TextView(requireContext()).apply {
                text = "${summary.second}점"
                textSize = 24f
                setTextColor(Ui.INK)
                typeface = Ui.displayTypeface(requireContext())
            })
            adapter.submit(repo.recentSessions())
        }
    }
}
