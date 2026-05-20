package kr.ac.pusan.sw_term

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kr.ac.pusan.sw_term.data.AppRepository
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {
    private val repo by lazy { AppRepository.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.PARCHMENT)
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24))
            setBackgroundColor(Ui.TILE)
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            addView(Ui.darkTitle(this@LoginActivity, "순공 교도소").apply {
                textSize = 40f
                gravity = Gravity.CENTER
            })
            addView(Ui.button(this@LoginActivity, "Google로 로그인").apply {
                setOnClickListener { startGoogleLogin() }
            })
            addView(Ui.spacer(this@LoginActivity, 10))
            addView(Ui.ghostButton(this@LoginActivity, "게스트로 시작").apply {
                setTextColor(Ui.PRIMARY_ON_DARK)
                background = Ui.pillSurface(this@LoginActivity, Color.TRANSPARENT, Ui.PRIMARY_ON_DARK)
                setOnClickListener { enterGuest() }
            })
        })
        setContentView(root)
    }

    private fun startGoogleLogin() {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .build()
        startActivityForResult(GoogleSignIn.getClient(this, options).signInIntent, RC_GOOGLE)
    }

    @Deprecated("Deprecated by Android API, acceptable for this compact project.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RC_GOOGLE) return
        val account = runCatching {
            GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        }.getOrNull()
        if (account == null) {
            enterGuest()
            return
        }
        lifecycleScope.launch {
            val user = repo.loginGoogle(
                userId = account.id ?: account.email ?: "google-user",
                nickname = account.displayName ?: account.email ?: "Google 사용자",
                profileImage = account.photoUrl?.toString()
            )
            enterMain(user.userId, user.nickname)
        }
    }

    private fun enterGuest() {
        lifecycleScope.launch {
            val user = repo.loginGuest()
            enterMain(user.userId, user.nickname)
        }
    }

    private fun enterMain(userId: String, nickname: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra("USER_ID", userId)
            putExtra("NICKNAME", nickname)
        })
        finish()
    }

    companion object {
        private const val RC_GOOGLE = 100
    }
}
