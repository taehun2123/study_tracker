package kr.ac.pusan.sw_term.ui

import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.setPadding
import androidx.recyclerview.widget.RecyclerView
import kr.ac.pusan.sw_term.data.StudySessionEntity
import kr.ac.pusan.sw_term.domain.StudyCalculator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordAdapter : RecyclerView.Adapter<RecordAdapter.Holder>() {
    private val items = mutableListOf<StudySessionEntity>()
    private val dateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)

    fun submit(list: List<StudySessionEntity>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val row = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(parent.context.dp(14))
            background = Ui.surface(parent.context)
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                bottomMargin = parent.context.dp(10)
            }
        }
        return Holder(row)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], dateFormat)
    }

    override fun getItemCount(): Int = items.size

    class Holder(private val row: LinearLayout) : RecyclerView.ViewHolder(row) {
        fun bind(item: StudySessionEntity, dateFormat: SimpleDateFormat) {
            row.removeAllViews()
            row.addView(TextView(row.context).apply {
                text = "${dateFormat.format(Date(item.startTime))}  ${StudyCalculator.formatDuration(item.pureFocusTimeMs)}"
                textSize = 17f
                setTextColor(Ui.INK)
                typeface = Ui.displayTypeface(row.context)
                letterSpacing = -0.01f
            })
            row.addView(TextView(row.context).apply {
                text = "집중점수 ${item.focusScore}점 · 감시관 출동 ${item.warningCount}회"
                textSize = 14f
                setTextColor(Ui.STEEL)
            })
        }
    }
}
