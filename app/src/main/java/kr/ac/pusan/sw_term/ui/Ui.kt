package kr.ac.pusan.sw_term.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.setPadding
import com.google.android.material.button.MaterialButton
import kr.ac.pusan.sw_term.R

object Ui {
    const val PRIMARY = 0xFF0066CC.toInt()
    const val PRIMARY_FOCUS = 0xFF0071E3.toInt()
    const val PRIMARY_ON_DARK = 0xFF2997FF.toInt()
    const val CANVAS = 0xFFFFFFFF.toInt()
    const val PARCHMENT = 0xFFF5F5F7.toInt()
    const val TILE = 0xFF272729.toInt()
    const val BLACK = 0xFF000000.toInt()
    const val INK = 0xFF1D1D1F.toInt()
    const val MUTED = 0xFF7A7A7A.toInt()
    const val HAIRLINE = 0xFFE0E0E0.toInt()
    const val STEEL = MUTED
    const val FLOOR = PARCHMENT
    const val GOLD = PRIMARY

    fun root(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(PARCHMENT)
        setPadding(context.dp(24))
        layoutParams = ViewGroup.LayoutParams(-1, -1)
    }

    fun scrollRoot(context: Context): Pair<ScrollView, LinearLayout> {
        val container = root(context).apply {
            layoutParams = ViewGroup.LayoutParams(-1, -2)
        }
        val scroll = ScrollView(context).apply {
            setBackgroundColor(PARCHMENT)
            addView(container)
        }
        return scroll to container
    }

    fun title(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 34f
        setTextColor(INK)
        typeface = displayTypeface(context)
        includeFontPadding = false
        letterSpacing = -0.01f
    }

    fun subtitle(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 17f
        setTextColor(INK)
        typeface = textTypeface(context)
        setPadding(0, context.dp(10), 0, context.dp(24))
        setLineSpacing(0f, 1.47f)
        letterSpacing = -0.01f
    }

    fun label(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 14f
        setTextColor(MUTED)
        typeface = textTypeface(context)
        letterSpacing = -0.01f
    }

    fun stat(context: Context, label: String, value: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(24))
            background = rounded(CANVAS, context.dp(18), HAIRLINE, 1)
            addView(label(context, label))
            addView(TextView(context).apply {
                text = value
                textSize = 34f
                setTextColor(INK)
                typeface = displayTypeface(context)
                letterSpacing = -0.01f
            })
        }
    }

    fun surface(context: Context, radius: Int = 18): GradientDrawable =
        rounded(CANVAS, context.dp(radius), HAIRLINE, 1)

    fun pillSurface(context: Context, fill: Int = CANVAS, stroke: Int = HAIRLINE): GradientDrawable =
        rounded(fill, context.dp(999), stroke, 1)

    fun button(context: Context, text: String): MaterialButton = MaterialButton(context).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = rounded(PRIMARY, context.dp(999), Color.TRANSPARENT, 0)
        cornerRadius = context.dp(999)
        minHeight = context.dp(44)
        minWidth = context.dp(96)
        textSize = 17f
        typeface = textTypeface(context)
        letterSpacing = 0f
        setPadding(context.dp(22), context.dp(8), context.dp(22), context.dp(8))
        stateListAnimator = null
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
            }
            false
        }
    }

    fun dangerButton(context: Context, text: String): MaterialButton = button(context, text).apply {
        setTextColor(Color.WHITE)
        background = rounded(INK, context.dp(8), Color.TRANSPARENT, 0)
        cornerRadius = context.dp(8)
    }

    fun ghostButton(context: Context, text: String): MaterialButton = button(context, text).apply {
        setTextColor(PRIMARY)
        background = pillSurface(context, Color.TRANSPARENT, PRIMARY)
        cornerRadius = context.dp(999)
    }

    fun spacer(context: Context, height: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(1, context.dp(height))
    }

    fun center(context: Context): LinearLayout = root(context).apply {
        gravity = Gravity.CENTER
    }

    fun darkTile(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(context.dp(24))
        setBackgroundColor(TILE)
    }

    fun darkTitle(context: Context, text: String): TextView = title(context, text).apply {
        setTextColor(Color.WHITE)
    }

    fun darkSubtitle(context: Context, text: String): TextView = subtitle(context, text).apply {
        setTextColor(0xFFCCCCCC.toInt())
    }

    fun rounded(fill: Int, radius: Int, stroke: Int, strokeWidth: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius.toFloat()
            if (strokeWidth > 0) setStroke(strokeWidth, stroke)
        }
    }

    fun displayTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.pretendard_extra_light)
            ?: Typeface.create("sans-serif-light", Typeface.NORMAL)

    fun textTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.pretendard_regular)
            ?: Typeface.create("sans-serif", Typeface.NORMAL)
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
