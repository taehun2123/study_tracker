package kr.ac.pusan.sw_term

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.material.button.MaterialButton
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {
    private val repo by lazy { AppRepository.get(this) }
    private lateinit var googleButton: MaterialButton
    private lateinit var loading: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.TILE)
        }
        root.addView(brandPanel(), LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actionPanel(), LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(16)
            rightMargin = dp(16)
            bottomMargin = dp(18)
        })
        setContentView(root)
    }

    private fun brandPanel(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(30), dp(34), dp(30), dp(26))
            addView(TextView(this@LoginActivity).apply {
                text = "FOCUS PRISON"
                textSize = 12f
                setTextColor(Ui.PRIMARY_ON_DARK)
                typeface = Ui.textTypeface(this@LoginActivity)
                gravity = Gravity.CENTER
                letterSpacing = 0.16f
            })
            addView(Ui.spacer(this@LoginActivity, 18))
            addView(Ui.darkTitle(this@LoginActivity, "순공 교도소").apply {
                textSize = 42f
                gravity = Gravity.CENTER
                letterSpacing = -0.02f
            })
            addView(Ui.spacer(this@LoginActivity, 12))
            addView(TextView(this@LoginActivity).apply {
                text = "집중하는 시간만 기록하세요.\nAI 감시관이 순공을 확인합니다."
                textSize = 16f
                setTextColor(0xFFCCCCCC.toInt())
                typeface = Ui.textTypeface(this@LoginActivity)
                gravity = Gravity.CENTER
                setLineSpacing(0f, 1.45f)
                letterSpacing = -0.01f
            })
        }

    private fun actionPanel(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(16))
            background = Ui.rounded(Ui.CANVAS, dp(28), Ui.HAIRLINE, 1)
            addView(TextView(this@LoginActivity).apply {
                text = "시작하기"
                textSize = 23f
                setTextColor(Ui.INK)
                typeface = Ui.displayTypeface(this@LoginActivity)
                letterSpacing = -0.01f
            })
            addView(TextView(this@LoginActivity).apply {
                text = "계정을 연결하면 공부 기록을 안전하게 동기화합니다."
                textSize = 14f
                setTextColor(Ui.MUTED)
                typeface = Ui.textTypeface(this@LoginActivity)
                setPadding(0, dp(6), 0, dp(20))
            })
            googleButton = Ui.button(this@LoginActivity, "Google 계정으로 계속").apply {
                setOnClickListener { startGoogleLogin() }
            }
            addView(googleButton, LinearLayout.LayoutParams(-1, dp(52)))
            addView(Ui.spacer(this@LoginActivity, 16))
            loading = Ui.loadingRow(this@LoginActivity, "로그인 중입니다.").apply {
                gravity = Gravity.CENTER
                visibility = View.INVISIBLE
            }
            addView(loading, LinearLayout.LayoutParams(-1, dp(28)))
        }

    private fun startGoogleLogin() {
        setLoading(true)
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .build()
        runCatching {
            startActivityForResult(GoogleSignIn.getClient(this, options).signInIntent, RC_GOOGLE)
        }.onFailure {
            setLoading(false)
        }
    }

    @Deprecated("Deprecated by Android API, acceptable for this compact project.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RC_GOOGLE) return
        val accountResult = runCatching {
            GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        }
        val account = accountResult.getOrNull()
        if (account == null) {
            handleGoogleLoginFailure(accountResult.exceptionOrNull())
            return
        }
        lifecycleScope.launch {
            setLoading(true)
            val user = repo.loginGoogle(
                userId = account.id ?: account.email ?: "google-user",
                nickname = account.displayName ?: account.email ?: "Google 사용자",
                profileImage = account.photoUrl?.toString()
            )
            enterMain(user.userId, user.nickname)
        }
    }

    private fun handleGoogleLoginFailure(error: Throwable?) {
        setLoading(false)
        val message = when ((error as? ApiException)?.statusCode) {
            CommonStatusCodes.CANCELED -> "Google 로그인이 취소되었습니다."
            CommonStatusCodes.NETWORK_ERROR -> "Google 로그인 실패: 휴대폰의 인터넷 또는 DNS 연결을 확인하세요."
            CommonStatusCodes.TIMEOUT -> "Google 로그인 실패: 연결 시간이 초과되었습니다."
            else -> "Google 로그인에 실패했습니다. 다시 시도하세요."
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun enterMain(userId: String, nickname: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra("USER_ID", userId)
            putExtra("NICKNAME", nickname)
        })
        finish()
    }

    private fun setLoading(isLoading: Boolean) {
        if (!::loading.isInitialized) return
        loading.visibility = if (isLoading) View.VISIBLE else View.INVISIBLE
        googleButton.isEnabled = !isLoading
    }

    companion object {
        private const val RC_GOOGLE = 100
    }
}
