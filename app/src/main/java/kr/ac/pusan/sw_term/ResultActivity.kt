package kr.ac.pusan.sw_term

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kr.ac.pusan.sw_term.ui.Ui
import kotlinx.coroutines.launch

class ResultActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessionId = intent.getStringExtra("SESSION_ID").orEmpty()
        val (scroll, root) = Ui.scrollRoot(this)
        root.addView(Ui.title(this, "오늘의 공부 결과"))
        root.addView(Ui.subtitle(this, "순공 시간과 감시관 출동 기록입니다."))
        lifecycleScope.launch {
            val repo = AppRepository.get(this@ResultActivity)
            val session = repo.session(sessionId)
            if (session == null) {
                root.addView(Ui.stat(this@ResultActivity, "결과", "세션 없음"))
                return@launch
            }
            val events = repo.events(sessionId)
            root.addView(Ui.stat(this@ResultActivity, "전체 시간", StudyCalculator.formatDuration(session.totalTimeMs)))
            root.addView(Ui.spacer(this@ResultActivity, 10))
            root.addView(Ui.stat(this@ResultActivity, "순공 시간", StudyCalculator.formatDuration(session.pureFocusTimeMs)))
            root.addView(Ui.spacer(this@ResultActivity, 10))
            root.addView(Ui.stat(this@ResultActivity, "집중 점수", "${session.focusScore}점"))
            root.addView(Ui.spacer(this@ResultActivity, 10))
            root.addView(Ui.stat(this@ResultActivity, "감시관 출동", "${session.warningCount}회"))
            root.addView(Ui.spacer(this@ResultActivity, 10))
            root.addView(
                Ui.stat(
                    this@ResultActivity,
                    "이탈 상세",
                    "얼굴 ${session.faceMissingCount} · 졸림 ${session.sleepyCount} · 고개 ${session.headAwayCount}"
                )
            )
            root.addView(Ui.spacer(this@ResultActivity, 18))
            root.addView(Ui.label(this@ResultActivity, "감시관 이벤트 로그"))
            if (events.isEmpty()) {
                root.addView(TextView(this@ResultActivity).apply {
                    text = "저장된 이탈 이벤트가 없습니다."
                    textSize = 17f
                    setTextColor(Ui.MUTED)
                    typeface = Ui.textTypeface(this@ResultActivity)
                })
            } else {
                events.forEachIndexed { index, event ->
                    root.addView(
                        Ui.stat(
                            this@ResultActivity,
                            "${index + 1}. ${event.eventType}",
                            StudyCalculator.formatDuration(event.durationMs)
                        )
                    )
                    root.addView(Ui.spacer(this@ResultActivity, 8))
                }
            }
            root.addView(Ui.spacer(this@ResultActivity, 18))
            root.addView(Ui.button(this@ResultActivity, "AI 피드백 / 변명타임").apply {
                setOnClickListener {
                    startActivity(Intent(this@ResultActivity, FeedbackActivity::class.java).apply {
                        putExtra("SESSION_ID", sessionId)
                    })
                }
            })
            root.addView(Ui.spacer(this@ResultActivity, 10))
            root.addView(Ui.button(this@ResultActivity, "결과 공유").apply {
                setOnClickListener {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "오늘 순공 ${StudyCalculator.formatDuration(session.pureFocusTimeMs)}, 집중점수 ${session.focusScore}점"
                        )
                    }
                    startActivity(Intent.createChooser(share, "공부 결과 공유"))
                }
            })
        }
        setContentView(scroll)
    }
}
