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
import kotlinx.coroutines.launch

class RankingFragment : Fragment() {
    private val rankingAdapter = RankingAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        return Ui.root(context).apply {
            addView(Ui.title(context, "부산대 컴공 2분반 랭킹"))
            addView(Ui.subtitle(context, "서버가 없으면 로컬 샘플 랭킹으로 안전하게 표시됩니다."))
            addView(RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = rankingAdapter
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            rankingAdapter.submit(AppRepository.get(requireContext()).rankings())
        }
    }
}
