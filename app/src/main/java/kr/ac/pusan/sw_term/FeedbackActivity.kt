package kr.ac.pusan.sw_term

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kr.ac.pusan.sw_term.ui.Ui
import kotlinx.coroutines.launch

class FeedbackActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessionId = intent.getStringExtra("SESSION_ID").orEmpty()
        val (scroll, root) = Ui.scrollRoot(this)
        val excuse = EditText(this).apply {
            hint = "변명하세요"
            minLines = 4
            setTextColor(Ui.INK)
            typeface = Ui.textTypeface(this@FeedbackActivity)
        }
        root.addView(Ui.title(this, "변명타임"))
        root.addView(Ui.subtitle(this, "감시관이 감지한 이탈 사유를 AI가 판정합니다."))
        lifecycleScope.launch {
            val repo = AppRepository.get(this@FeedbackActivity)
            val session = repo.session(sessionId)
            val events = repo.events(sessionId)
            if (session != null) {
                root.addView(Ui.stat(this@FeedbackActivity, "순공 시간", StudyCalculator.formatDuration(session.pureFocusTimeMs)))
                root.addView(Ui.spacer(this@FeedbackActivity, 10))
                root.addView(Ui.stat(this@FeedbackActivity, "감지 내역", "경고 ${session.warningCount}회 · 이벤트 ${events.size}개"))
                root.addView(Ui.spacer(this@FeedbackActivity, 18))
            }
        }
        root.addView(excuse)
        root.addView(Ui.spacer(this, 12))
        root.addView(Ui.button(this, "제출하기").apply {
            setOnClickListener {
                lifecycleScope.launch {
                    val repo = AppRepository.get(this@FeedbackActivity)
                    val session = repo.session(sessionId)
                    if (session == null) {
                        startActivity(Intent(this@FeedbackActivity, FeedbackResultActivity::class.java).apply {
                            putExtra("ERROR_MESSAGE", "세션을 찾을 수 없습니다.")
                        })
                    } else {
                        val feedback = repo.feedback(session, excuse.text.toString())
                        repo.applyFeedback(session, feedback)
                        startActivity(Intent(this@FeedbackActivity, FeedbackResultActivity::class.java).apply {
                            putExtra("SESSION_ID", sessionId)
                            putExtra("EXCUSE", excuse.text.toString())
                            putExtra("FEEDBACK_MESSAGE", feedback.message)
                            putExtra("JUDGEMENT", feedback.judgement)
                            putExtra("ACCEPTED_MS", feedback.acceptedMs)
                        })
                        finish()
                    }
                }
            }
        })
        setContentView(scroll)
    }
}
