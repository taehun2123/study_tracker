package kr.ac.pusan.sw_term.ui

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import kr.ac.pusan.sw_term.R

class HomeFragment : Fragment() {
    private lateinit var personalTab: MaterialButton
    private lateinit var calendarTab: MaterialButton
    private lateinit var groupTab: MaterialButton
    private var selectedTab = TAB_PERSONAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedTab = savedInstanceState?.getInt(KEY_SELECTED_TAB) ?: TAB_PERSONAL
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val contentId = R.id.home_tab_content
        val root = Ui.root(context)
        root.addView(Ui.title(context, "홈"))
        root.addView(Ui.subtitle(context, "나의 기록, 달력, 조직 현황을 확인합니다."))
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            personalTab = tabButton("개인") { selectTab(TAB_PERSONAL, contentId) }
            calendarTab = tabButton("달력") { selectTab(TAB_CALENDAR, contentId) }
            groupTab = tabButton("조직") { selectTab(TAB_GROUP, contentId) }
            addView(personalTab, LinearLayout.LayoutParams(0, context.dp(44), 1f))
            addView(View(context), LinearLayout.LayoutParams(context.dp(6), 1))
            addView(calendarTab, LinearLayout.LayoutParams(0, context.dp(44), 1f))
            addView(View(context), LinearLayout.LayoutParams(context.dp(6), 1))
            addView(groupTab, LinearLayout.LayoutParams(0, context.dp(44), 1f))
        })
        root.addView(Ui.spacer(context, 18))
        root.addView(FrameLayout(context).apply {
            id = contentId
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        })
        root.post { selectTab(selectedTab, contentId) }
        return root
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_SELECTED_TAB, selectedTab)
        super.onSaveInstanceState(outState)
    }

    private fun tabButton(text: String, action: () -> Unit): MaterialButton =
        Ui.ghostButton(requireContext(), text).apply { setOnClickListener { action() } }

    private fun selectTab(tab: Int, contentId: Int) {
        selectedTab = tab
        styleTab(personalTab, tab == TAB_PERSONAL)
        styleTab(calendarTab, tab == TAB_CALENDAR)
        styleTab(groupTab, tab == TAB_GROUP)
        val current = childFragmentManager.findFragmentById(contentId)
        val correctFragment = when (tab) {
            TAB_PERSONAL -> current is PersonalRecordFragment
            TAB_CALENDAR -> current is CalendarRecordFragment
            else -> current is RankingFragment
        }
        if (correctFragment) return
        val fragment = when (tab) {
            TAB_PERSONAL -> PersonalRecordFragment()
            TAB_CALENDAR -> CalendarRecordFragment()
            else -> RankingFragment()
        }
        childFragmentManager.beginTransaction().replace(contentId, fragment).commit()
    }

    private fun styleTab(button: MaterialButton, selected: Boolean) {
        button.setTextColor(if (selected) Color.WHITE else Ui.PRIMARY)
        button.background = if (selected) {
            Ui.pillSurface(requireContext(), Ui.PRIMARY, Ui.PRIMARY)
        } else {
            Ui.pillSurface(requireContext(), Color.TRANSPARENT, Ui.HAIRLINE)
        }
    }

    companion object {
        private const val KEY_SELECTED_TAB = "selected_tab"
        private const val TAB_PERSONAL = 0
        private const val TAB_CALENDAR = 1
        private const val TAB_GROUP = 2
    }
}
