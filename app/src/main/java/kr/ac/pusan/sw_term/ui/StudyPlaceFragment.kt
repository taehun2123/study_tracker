package kr.ac.pusan.sw_term.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.data.StudyPlace
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

class StudyPlaceFragment : Fragment() {
    private lateinit var root: LinearLayout
    private var loadJob: Job? = null
    private var selectedQuery = QUERY_STUDY_CAFE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedQuery = savedInstanceState?.getString(KEY_SELECTED_QUERY)
            ?.takeIf { it in QUERIES }
            ?: QUERY_STUDY_CAFE
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val (scroll, content) = Ui.scrollRoot(requireContext())
        root = content
        renderLoading()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        loadPlaces()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_SELECTED_QUERY, selectedQuery)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        super.onDestroyView()
    }

    private fun loadPlaces() {
        if (!::root.isInitialized) return
        renderLoading()
        loadJob?.cancel()
        val repo = AppRepository.get(requireContext())
        if (!repo.hasKakaoLocalApiKey()) {
            renderMessage(
                title = "Kakao Local API 키가 필요합니다.",
                detail = "KAKAO_REST_API_KEY를 설정하면 부산대 주변 장소를 불러옵니다.",
                showRetry = false
            )
            return
        }
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching { repo.nearbyStudyPlaces(selectedQuery) }
            if (!isAdded) return@launch
            result
                .onSuccess { renderPlaces(it) }
                .onFailure {
                    renderMessage(
                        title = "장소를 불러오지 못했습니다.",
                        detail = it.message ?: "네트워크 상태와 Kakao REST API 키를 확인하세요.",
                        showRetry = true
                    )
                }
        }
    }

    private fun renderLoading() {
        if (!::root.isInitialized) return
        val context = requireContext()
        root.removeAllViews()
        renderHeader()
        repeat(4) { root.addView(Ui.skeleton(context, 78)) }
    }

    private fun renderPlaces(places: List<StudyPlace>) {
        if (!isAdded) return
        val context = requireContext()
        root.removeAllViews()
        renderHeader()
        if (places.isEmpty()) {
            root.addView(messagePanel("검색 결과가 없습니다.", "다른 분류를 선택해 보세요."))
            return
        }
        root.addView(Ui.label(context, "부산대 반경 2.5km · ${places.size}곳"))
        root.addView(Ui.spacer(context, 10))
        places.forEach { place ->
            root.addView(placeRow(place), LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = context.dp(10)
            })
        }
    }

    private fun renderMessage(title: String, detail: String, showRetry: Boolean) {
        if (!isAdded) return
        root.removeAllViews()
        renderHeader()
        root.addView(messagePanel(title, detail))
        if (showRetry) {
            root.addView(Ui.spacer(requireContext(), 14))
            root.addView(Ui.button(requireContext(), "다시 시도").apply {
                setOnClickListener { loadPlaces() }
            }, LinearLayout.LayoutParams(-1, requireContext().dp(48)))
        }
    }

    private fun renderHeader() {
        val context = requireContext()
        root.addView(Ui.title(context, "주변 공부 장소"))
        root.addView(Ui.subtitle(context, "부산대 주변의 스터디카페, 도서관, 카페를 확인합니다."))
        root.addView(querySelector())
        root.addView(Ui.spacer(context, 16))
    }

    private fun querySelector(): LinearLayout {
        val context = requireContext()
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            QUERIES.forEachIndexed { index, query ->
                if (index > 0) addView(View(context), LinearLayout.LayoutParams(context.dp(6), 1))
                addView(queryButton(query), LinearLayout.LayoutParams(0, context.dp(42), 1f))
            }
        }
    }

    private fun queryButton(query: String): MaterialButton =
        Ui.ghostButton(requireContext(), query).apply {
            val selected = query == selectedQuery
            setTextColor(if (selected) Color.WHITE else Ui.PRIMARY)
            background = if (selected) {
                Ui.pillSurface(requireContext(), Ui.PRIMARY, Ui.PRIMARY)
            } else {
                Ui.pillSurface(requireContext(), Color.TRANSPARENT, Ui.HAIRLINE)
            }
            setOnClickListener {
                if (selectedQuery != query) {
                    selectedQuery = query
                    loadPlaces()
                }
            }
        }

    private fun placeRow(place: StudyPlace): LinearLayout {
        val context = requireContext()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(18), context.dp(14), context.dp(18), context.dp(14))
            background = Ui.surface(context, 14)
            isClickable = true
            isFocusable = true
            setOnClickListener { openPlace(place) }
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(TextView(context).apply {
                    text = place.name
                    textSize = 17f
                    setTextColor(Ui.INK)
                    typeface = Ui.textTypeface(context)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                })
                place.distanceMeters?.let {
                    addView(TextView(context).apply {
                        text = formatDistance(it)
                        textSize = 13f
                        setTextColor(Ui.PRIMARY)
                        typeface = Ui.textTypeface(context)
                        setPadding(context.dp(10), context.dp(3), context.dp(10), context.dp(3))
                        background = Ui.pillSurface(context, 0xFFE8F2FF.toInt(), Color.TRANSPARENT)
                    })
                }
            })
            addView(Ui.spacer(context, 6))
            addView(TextView(context).apply {
                text = if (place.phone.isBlank()) place.category else "${place.category} · ${place.phone}"
                textSize = 14f
                setTextColor(Ui.MUTED)
                typeface = Ui.textTypeface(context)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (place.address.isNotBlank()) {
                addView(Ui.spacer(context, 4))
                addView(TextView(context).apply {
                    text = place.address
                    textSize = 14f
                    setTextColor(Ui.INK)
                    typeface = Ui.textTypeface(context)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
        }
    }

    private fun messagePanel(title: String, detail: String): LinearLayout {
        val context = requireContext()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(18), context.dp(16), context.dp(18), context.dp(16))
            background = Ui.surface(context, 14)
            addView(TextView(context).apply {
                text = title
                textSize = 17f
                setTextColor(Ui.INK)
                typeface = Ui.textTypeface(context)
            })
            addView(Ui.spacer(context, 6))
            addView(TextView(context).apply {
                text = detail
                textSize = 14f
                setTextColor(Ui.MUTED)
                typeface = Ui.textTypeface(context)
                setLineSpacing(0f, 1.35f)
            })
        }
    }

    private fun openPlace(place: StudyPlace) {
        val url = place.placeUrl.takeIf { it.isNotBlank() } ?: run {
            Toast.makeText(requireContext(), "카카오맵 URL이 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure { error ->
            if (error is ActivityNotFoundException) {
                Toast.makeText(requireContext(), "장소 URL을 열 앱이 없습니다.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatDistance(meters: Int): String =
        if (meters >= 1000) {
            String.format(Locale.KOREA, "%.1fkm", meters / 1000.0)
        } else {
            "${meters}m"
        }

    companion object {
        private const val KEY_SELECTED_QUERY = "selected_query"
        private const val QUERY_STUDY_CAFE = "스터디카페"
        private val QUERIES = listOf(QUERY_STUDY_CAFE, "도서관", "카페")
    }
}
