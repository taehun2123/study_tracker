package kr.ac.pusan.sw_term

import android.content.Intent
import android.graphics.Color
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationBarView
import kr.ac.pusan.sw_term.ui.MainPagerAdapter
import kr.ac.pusan.sw_term.ui.Ui
import kr.ac.pusan.sw_term.ui.dp

class MainActivity : AppCompatActivity() {
    private lateinit var pager: ViewPager2
    private lateinit var bottomNavigation: BottomNavigationView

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
            layoutParams = LinearLayout.LayoutParams(-1, dp(88))
        }
        bottomNavigation = BottomNavigationView(this).apply {
            background = Ui.rounded(Ui.CANVAS, dp(28), Ui.HAIRLINE, 1)
            menu.clear()
            inflateMenu(R.menu.menu_bottom_nav)
            labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_UNLABELED
            itemIconTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf(-android.R.attr.state_checked)
                ),
                intArrayOf(Ui.PRIMARY, Ui.MUTED)
            )
            itemRippleColor = ColorStateList.valueOf(0x110066CC)
            itemActiveIndicatorColor = ColorStateList.valueOf(0x110066CC)
            setOnItemSelectedListener { item ->
                when (item.itemId) {
                    R.id.nav_records -> {
                        pager.currentItem = 0
                        true
                    }
                    R.id.nav_ranking -> {
                        pager.currentItem = 1
                        true
                    }
                    R.id.nav_start -> {
                        startStudy()
                        false
                    }
                    R.id.nav_settings -> {
                        pager.currentItem = 2
                        true
                    }
                    else -> false
                }
            }
        }
        shell.addView(bottomNavigation, FrameLayout.LayoutParams(-1, dp(64), Gravity.CENTER))
        return shell
    }

    private fun updateNavState(position: Int) {
        if (!::bottomNavigation.isInitialized) return
        bottomNavigation.menu.findItem(
            when (position) {
                0 -> R.id.nav_records
                1 -> R.id.nav_ranking
                else -> R.id.nav_settings
            }
        )?.isChecked = true
    }

    private fun startStudy() {
        startActivity(Intent(this, StudyActivity::class.java).apply {
            putExtra("USER_ID", intent.getStringExtra("USER_ID") ?: "guest")
            putExtra("GROUP_ID", "pnu-cse-2")
        })
    }
}
