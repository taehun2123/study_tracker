package kr.ac.pusan.sw_term

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.setPadding
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kr.ac.pusan.sw_term.ui.MainPagerAdapter
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp

class MainActivity : AppCompatActivity() {
    private lateinit var pager: ViewPager2
    private val navItems = mutableListOf<NavItemView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.PARCHMENT)
        }
        pager = ViewPager2(this).apply {
            adapter = MainPagerAdapter(this@MainActivity)
            isUserInputEnabled = true
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        root.addView(pager)
        root.addView(bottomBar())
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateNavState(position)
            }
        })
        setContentView(root)
        updateNavState(0)
    }

    private fun bottomBar(): FrameLayout {
        val shell = FrameLayout(this).apply {
            setBackgroundColor(Ui.PARCHMENT)
            setPadding(dp(16), dp(8), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, dp(108))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.rounded(Ui.CANVAS, dp(28), Ui.HAIRLINE, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        navItems.clear()
        row.addView(navItem("홈", R.drawable.ic_nav_history) {
            pager.currentItem = 0
        })
        row.addView(navItem("장소찾기", R.drawable.ic_nav_place) {
            pager.currentItem = 1
        })
        row.addView(navItem("공부 시작", R.drawable.ic_nav_play) {
            confirmStudyStart()
        })
        row.addView(navItem("내 정보", R.drawable.ic_nav_account) {
            pager.currentItem = 2
        })
        row.addView(navItem("설정", R.drawable.ic_nav_settings) {
            pager.currentItem = 3
        })
        shell.addView(row, FrameLayout.LayoutParams(-1, dp(84), Gravity.CENTER))
        return shell
    }

    private fun navItem(title: String, iconRes: Int, action: () -> Unit): LinearLayout {
        val icon = ImageView(this).apply {
            setImageDrawable(AppCompatResources.getDrawable(this@MainActivity, iconRes))
            imageTintList = ColorStateList.valueOf(Ui.MUTED)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        }
        val label = TextView(this).apply {
            text = title
            textSize = 12f
            includeFontPadding = false
            setTextColor(Ui.MUTED)
            typeface = Ui.textTypeface(this@MainActivity)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(7), 0, 0)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = Ui.rounded(android.graphics.Color.TRANSPARENT, dp(24), android.graphics.Color.TRANSPARENT, 0)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            addView(icon)
            addView(label, LinearLayout.LayoutParams(-1, -2))
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
            setOnClickListener { action() }
            navItems += NavItemView(this, icon, label)
        }
    }

    private fun updateNavState(position: Int) {
        if (navItems.isEmpty()) return
        val selectedIndex = when (position) {
            0 -> 0
            1 -> 1
            2 -> 3
            else -> 4
        }
        navItems.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val color = if (selected) Ui.PRIMARY else Ui.MUTED
            item.container.background = if (selected) {
                Ui.rounded(0xFFEAF3FF.toInt(), dp(24), android.graphics.Color.TRANSPARENT, 0)
            } else {
                Ui.rounded(android.graphics.Color.TRANSPARENT, dp(24), android.graphics.Color.TRANSPARENT, 0)
            }
            item.icon.imageTintList = ColorStateList.valueOf(color)
            item.label.setTextColor(color)
        }
    }

    private fun startStudy() {
        startActivity(Intent(this, StudyActivity::class.java).apply {
            intent.getStringExtra("USER_ID")?.let { putExtra("USER_ID", it) }
        })
    }

    private fun confirmStudyStart() {
        MaterialAlertDialogBuilder(this)
            .setTitle("공부를 시작할까요?")
            .setMessage("시작하면 카메라 기반 집중 감시와 공부 시간이 기록됩니다.")
            .setNegativeButton("취소", null)
            .setPositiveButton("확인") { _, _ -> startStudy() }
            .show()
    }

    private data class NavItemView(
        val container: View,
        val icon: ImageView,
        val label: TextView
    )
}
