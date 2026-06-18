package kr.ac.pusan.sw_term.ui

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.daysOfWeek
import com.kizitonwose.calendar.view.CalendarView
import com.kizitonwose.calendar.view.MonthDayBinder
import com.kizitonwose.calendar.view.ViewContainer
import kr.ac.pusan.sw_term.R
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.DailyStudySummary
import kr.ac.pusan.sw_term.data.StudySessionEntity
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class CalendarRecordFragment : Fragment() {
    private lateinit var calendarView: CalendarView
    private lateinit var monthTitle: TextView
    private lateinit var selectedContent: LinearLayout
    private var selectedDate = LocalDate.now()
    private var monthSummaries: Map<LocalDate, DailyStudySummary> = emptyMap()
    private var monthLoadJob: Job? = null
    private var dateLoadJob: Job? = null
    private val monthFormatter = DateTimeFormatter.ofPattern("yyyy년 M월", Locale.KOREA)
    private val dateFormatter = DateTimeFormatter.ofPattern("M월 d일 기록", Locale.KOREA)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedDate = savedInstanceState?.getString(KEY_SELECTED_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.coerceAtMost(LocalDate.now())
            ?: LocalDate.now()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val (scroll, root) = Ui.scrollRoot(context)
        monthTitle = TextView(context).apply {
            textSize = 18f
            setTextColor(Ui.INK)
            typeface = Ui.textTypeface(context)
        }
        root.addView(monthTitle)
        root.addView(Ui.spacer(context, 8))
        root.addView(weekHeader())
        calendarView = inflater.inflate(R.layout.view_study_calendar, root, false) as CalendarView
        root.addView(calendarView, LinearLayout.LayoutParams(-1, context.dp(282)))
        root.addView(Ui.spacer(context, 8))
        selectedContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        root.addView(selectedContent)
        bindCalendar()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        loadMonth(YearMonth.from(selectedDate))
        loadDate(selectedDate)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_SELECTED_DATE, selectedDate.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        monthLoadJob?.cancel()
        dateLoadJob?.cancel()
        super.onDestroyView()
    }

    private fun bindCalendar() {
        calendarView.dayBinder = object : MonthDayBinder<DayContainer> {
            override fun create(view: View) = DayContainer(view)

            override fun bind(container: DayContainer, data: CalendarDay) {
                container.day = data
                val isCurrentMonth = data.position == DayPosition.MonthDate
                container.root.visibility = if (isCurrentMonth) View.VISIBLE else View.INVISIBLE
                if (!isCurrentMonth) {
                    container.root.isEnabled = false
                    container.number.text = ""
                    container.detail.text = ""
                    return
                }
                val selectable = isCurrentMonth && !data.date.isAfter(LocalDate.now())
                val summary = if (isCurrentMonth) monthSummaries[data.date] else null
                container.number.text = data.date.dayOfMonth.toString()
                container.number.setTextColor(
                    when {
                        data.date == LocalDate.now() -> Ui.PRIMARY
                        selectable -> Ui.INK
                        else -> 0xFFB8B8BD.toInt()
                    }
                )
                container.number.typeface = if (data.date == LocalDate.now()) {
                    Typeface.DEFAULT_BOLD
                } else {
                    Typeface.DEFAULT
                }
                container.detail.text = summary?.let {
                    "${shortCellDuration(it.pureFocusTimeMs)} · ${it.averageFocusScore}"
                }.orEmpty()
                container.detail.setTextColor(Ui.PRIMARY)
                container.root.background = if (selectable && data.date == selectedDate) {
                    Ui.rounded(0xFFE8F2FF.toInt(), requireContext().dp(10), Ui.PRIMARY, 1)
                } else {
                    null
                }
                container.root.isEnabled = selectable
            }
        }

        val currentMonth = YearMonth.from(selectedDate)
        calendarView.setup(currentMonth.minusMonths(24), YearMonth.now(), daysOfWeek().first())
        calendarView.monthScrollListener = { month ->
            monthTitle.text = month.yearMonth.format(monthFormatter)
            loadMonth(month.yearMonth)
        }
        monthTitle.text = currentMonth.format(monthFormatter)
        calendarView.scrollToMonth(currentMonth)
    }

    private fun weekHeader(): LinearLayout {
        val context = requireContext()
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            daysOfWeek().forEach { dayOfWeek ->
                addView(TextView(context).apply {
                    text = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREA)
                    gravity = android.view.Gravity.CENTER
                    textSize = 12f
                    setTextColor(Ui.MUTED)
                    typeface = Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, context.dp(24), 1f))
            }
        }
    }

    private fun loadMonth(month: YearMonth) {
        if (!::calendarView.isInitialized) return
        val firstDayMillis = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        monthLoadJob?.cancel()
        monthLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            monthSummaries = AppRepository.get(requireContext())
                .summariesForMonth(firstDayMillis)
                .associateBy { it.dayStartMs.toLocalDate() }
            calendarView.notifyMonthChanged(month)
        }
    }

    private fun loadDate(date: LocalDate) {
        if (!::selectedContent.isInitialized) return
        renderSelectedLoading(date)
        dateLoadJob?.cancel()
        dateLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            val dateMillis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val repo = AppRepository.get(requireContext())
            val summary = repo.summaryForDate(dateMillis)
            val sessions = repo.sessionsForDate(dateMillis)
            if (date == selectedDate) renderSelectedRecords(date, summary, sessions)
        }
    }

    private fun renderSelectedLoading(date: LocalDate) {
        val context = requireContext()
        selectedContent.removeAllViews()
        selectedContent.addView(Ui.label(context, date.format(dateFormatter)))
        selectedContent.addView(Ui.spacer(context, 8))
        selectedContent.addView(Ui.skeleton(context, 54))
    }

    private fun renderSelectedRecords(
        date: LocalDate,
        summary: Pair<Long, Int>,
        sessions: List<StudySessionEntity>
    ) {
        if (!isAdded) return
        val context = requireContext()
        selectedContent.removeAllViews()
        selectedContent.addView(Ui.label(context, "선택한 날짜"))
        selectedContent.addView(Ui.spacer(context, 6))
        selectedContent.addView(
            Ui.stat(
                context,
                date.format(dateFormatter),
                "${StudyCalculator.formatDuration(summary.first)} · ${summary.second}점"
            )
        )
        selectedContent.addView(Ui.spacer(context, 10))
        selectedContent.addView(Ui.label(context, "공부 세션 ${sessions.size}개"))
        selectedContent.addView(Ui.spacer(context, 8))
        if (sessions.isEmpty()) {
            selectedContent.addView(Ui.subtitle(context, "선택한 날짜에 저장된 공부 기록이 없습니다."))
        } else {
            val shownSessions = sessions.take(MAX_VISIBLE_SESSIONS)
            if (sessions.size > MAX_VISIBLE_SESSIONS) {
                selectedContent.addView(Ui.label(context, "최근 ${MAX_VISIBLE_SESSIONS}개 기록을 표시합니다."))
                selectedContent.addView(Ui.spacer(context, 8))
            }
            selectedContent.addView(RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = RecordAdapter().apply { submit(shownSessions) }
                isNestedScrollingEnabled = false
                layoutParams = LinearLayout.LayoutParams(-1, -2)
            })
        }
        selectedContent.addView(Ui.spacer(context, 16))
    }

    private fun shortCellDuration(ms: Long): String {
        val minutes = (ms / 60_000L).coerceAtLeast(0L)
        return if (minutes >= 60) "${minutes / 60}h" else "${minutes}m"
    }

    private fun Long.toLocalDate(): LocalDate =
        Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

    private inner class DayContainer(view: View) : ViewContainer(view) {
        val root: LinearLayout = view.findViewById(R.id.day_surface)
        val number: TextView = view.findViewById(R.id.day_number)
        val detail: TextView = view.findViewById(R.id.day_summary)
        lateinit var day: CalendarDay

        init {
            view.setOnClickListener {
                if (root.isEnabled && day.date != selectedDate) {
                    val previous = selectedDate
                    selectedDate = day.date
                    calendarView.notifyDateChanged(previous)
                    calendarView.notifyDateChanged(selectedDate)
                    loadDate(selectedDate)
                }
            }
        }
    }

    companion object {
        private const val KEY_SELECTED_DATE = "selected_date"
        private const val MAX_VISIBLE_SESSIONS = 5
    }
}
