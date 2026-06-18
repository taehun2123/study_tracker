package kr.ac.pusan.sw_term

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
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
        val progress = Ui.loadingRow(this, "Mistral AI가 판정하는 중입니다.").apply {
            visibility = View.GONE
        }
        val submit = Ui.button(this, "제출하기")
        submit.setOnClickListener {
            submit.isEnabled = false
            progress.visibility = View.VISIBLE
            lifecycleScope.launch {
                runCatching {
                    val repo = AppRepository.get(this@FeedbackActivity)
                    val session = repo.session(sessionId)
                    if (session == null) {
                        startActivity(Intent(this@FeedbackActivity, FeedbackResultActivity::class.java).apply {
                            putExtra("ERROR_MESSAGE", "세션을 찾을 수 없습니다.")
                        })
                    } else {
                        val feedback = repo.feedback(session, excuse.text.toString())
                        Ui.showTopSyncNotice(this@FeedbackActivity, "수정된 기록을 외부 저장소와 동기화 중입니다.")
                        repo.applyFeedback(session, feedback)
                        startActivity(Intent(this@FeedbackActivity, FeedbackResultActivity::class.java).apply {
                            putExtra("SESSION_ID", sessionId)
                            putExtra("EXCUSE", excuse.text.toString())
                            putExtra("FEEDBACK_MESSAGE", feedback.message)
                            putExtra("JUDGEMENT", feedback.summary)
                            putExtra("ACCEPTED_MS", feedback.acceptedMs)
                        })
                        finish()
                    }
                }.onFailure {
                    startActivity(Intent(this@FeedbackActivity, FeedbackResultActivity::class.java).apply {
                        putExtra("ERROR_MESSAGE", "피드백 처리 중 문제가 발생했습니다. 잠시 후 다시 시도하세요.")
                    })
                }
                if (!isFinishing && !isDestroyed) {
                    submit.isEnabled = true
                    progress.visibility = View.GONE
                }
            }
        }
        root.addView(submit)
        root.addView(Ui.spacer(this, 14))
        root.addView(progress, LinearLayout.LayoutParams(-1, -2))
        setContentView(scroll)
    }
}
