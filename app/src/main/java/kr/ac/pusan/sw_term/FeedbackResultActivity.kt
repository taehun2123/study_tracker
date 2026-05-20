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

class FeedbackResultActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, root) = Ui.scrollRoot(this)
        val sessionId = intent.getStringExtra("SESSION_ID").orEmpty()
        val error = intent.getStringExtra("ERROR_MESSAGE")
        val feedbackMessage = intent.getStringExtra("FEEDBACK_MESSAGE").orEmpty()
        val judgement = intent.getStringExtra("JUDGEMENT").orEmpty()
        val acceptedMs = intent.getLongExtra("ACCEPTED_MS", 0L)
        val excuse = intent.getStringExtra("EXCUSE").orEmpty()

        root.addView(Ui.title(this, "AI 판결 결과"))
        root.addView(Ui.subtitle(this, "감시관이 제출한 변명을 검토했습니다."))

        if (error != null) {
            root.addView(Ui.stat(this, "오류", error))
        } else {
            lifecycleScope.launch {
                val session = AppRepository.get(this@FeedbackResultActivity).session(sessionId)
                if (session != null) {
                    root.addView(Ui.stat(this@FeedbackResultActivity, "최종 인정 순공", StudyCalculator.formatDuration(session.pureFocusTimeMs)))
                    root.addView(Ui.spacer(this@FeedbackResultActivity, 10))
                    root.addView(Ui.stat(this@FeedbackResultActivity, "AI 인정 시간", "${acceptedMs / 60_000}분"))
                    root.addView(Ui.spacer(this@FeedbackResultActivity, 10))
                    root.addView(Ui.stat(this@FeedbackResultActivity, "판정", judgement.ifBlank { "로컬 판정" }))
                    root.addView(Ui.spacer(this@FeedbackResultActivity, 18))
                }
                root.addView(Ui.label(this@FeedbackResultActivity, "제출한 변명"))
                root.addView(bodyText(excuse.ifBlank { "입력된 변명이 없습니다." }))
                root.addView(Ui.spacer(this@FeedbackResultActivity, 18))
                root.addView(Ui.label(this@FeedbackResultActivity, "피드백"))
                root.addView(bodyText(feedbackMessage.ifBlank { "피드백을 생성하지 못했습니다." }))
                addActions(root)
            }
        }
        if (error != null) addActions(root)
        setContentView(scroll)
    }

    private fun bodyText(textValue: String): TextView = TextView(this).apply {
        text = textValue
        textSize = 17f
        setTextColor(Ui.INK)
        typeface = Ui.textTypeface(this@FeedbackResultActivity)
        setLineSpacing(0f, 1.47f)
    }

    private fun addActions(root: android.widget.LinearLayout) {
        root.addView(Ui.spacer(this, 24))
        root.addView(Ui.button(this, "홈으로 돌아가기").apply {
            setOnClickListener {
                startActivity(Intent(this@FeedbackResultActivity, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra("USER_ID", "guest")
                    putExtra("GROUP_ID", "pnu-cse-2")
                })
                finish()
            }
        })
        root.addView(Ui.spacer(this, 10))
        root.addView(Ui.ghostButton(this, "결과 다시 보기").apply {
            setOnClickListener {
                startActivity(Intent(this@FeedbackResultActivity, ResultActivity::class.java).apply {
                    putExtra("SESSION_ID", intent.getStringExtra("SESSION_ID").orEmpty())
                })
            }
        })
    }
}
