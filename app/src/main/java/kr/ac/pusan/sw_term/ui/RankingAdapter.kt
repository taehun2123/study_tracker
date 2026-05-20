package kr.ac.pusan.sw_term.ui

import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.setPadding
import androidx.recyclerview.widget.RecyclerView
import kr.ac.pusan.sw_term.data.RankingItem
import kr.ac.pusan.sw_term.domain.StudyCalculator

class RankingAdapter : RecyclerView.Adapter<RankingAdapter.Holder>() {
    private val items = mutableListOf<RankingItem>()

    fun submit(list: List<RankingItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val row = LinearLayout(parent.context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(parent.context.dp(14))
            background = Ui.surface(parent.context)
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                bottomMargin = parent.context.dp(10)
            }
        }
        return Holder(row)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class Holder(private val row: LinearLayout) : RecyclerView.ViewHolder(row) {
        fun bind(item: RankingItem) {
            row.removeAllViews()
            row.addView(TextView(row.context).apply {
                text = "${item.rank}위"
                textSize = 18f
                setTextColor(Ui.PRIMARY)
                typeface = Ui.displayTypeface(row.context)
                width = row.context.dp(56)
            })
            row.addView(TextView(row.context).apply {
                text = "${item.nickname}\n${StudyCalculator.formatDuration(item.pureFocusTimeMs)} · ${item.focusScore}점"
                textSize = 15f
                setTextColor(Ui.INK)
            })
        }
    }
}
