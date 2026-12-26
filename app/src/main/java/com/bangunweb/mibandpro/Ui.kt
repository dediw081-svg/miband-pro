package com.bangunweb.mibandpro

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.label(text: String, sizeSp: Float = 14f, color: Int = R.color.text_secondary, bold: Boolean = false): TextView {
    return TextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(getColor(color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
    }
}

fun Context.title(text: String, sizeSp: Float = 20f): TextView = label(text, sizeSp, R.color.text_primary, true)

fun Context.button(text: String, primary: Boolean = false, onClick: () -> Unit): MaterialButton {
    val b = MaterialButton(this)
    b.text = text
    b.isAllCaps = false
    b.textSize = 14f
    if (primary) {
        b.setBackgroundColor(getColor(R.color.primary))
        b.setTextColor(Color.WHITE)
    } else {
        b.setBackgroundColor(getColor(R.color.chip_bg))
        b.setTextColor(getColor(R.color.primary_dark))
    }
    b.setOnClickListener { onClick() }
    return b
}

fun Context.card(titleText: String? = null): Pair<MaterialCardView, LinearLayout> {
    val card = MaterialCardView(this)
    card.radius = dp(18).toFloat()
    card.cardElevation = dp(0).toFloat()
    card.strokeWidth = 0
    card.setCardBackgroundColor(getColor(R.color.surface))
    val lp = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.setMargins(dp(14), dp(6), dp(14), dp(6))
    card.layoutParams = lp
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(dp(16), dp(14), dp(16), dp(14))
    card.addView(col)
    if (titleText != null) {
        col.addView(label(titleText, 13f, R.color.text_secondary, true).apply {
            setPadding(0, 0, 0, dp(8))
        })
    }
    return card to col
}

fun Context.scrollPage(): Pair<ScrollView, LinearLayout> {
    val sv = ScrollView(this)
    sv.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    sv.setBackgroundColor(getColor(R.color.bg))
    sv.isFillViewport = true
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(0, dp(10), 0, dp(24))
    sv.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    return sv to col
}

fun Context.metricRow(labelText: String, valueText: String): LinearLayout {
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.setPadding(0, dp(6), 0, dp(6))
    val l = label(labelText, 15f, R.color.text_secondary)
    l.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    val v = label(valueText, 16f, R.color.text_primary, true)
    v.gravity = Gravity.END
    row.addView(l)
    row.addView(v)
    return row
}

fun Context.input(hintText: String, numeric: Boolean = true): EditText {
    val e = EditText(this)
    e.hint = hintText
    e.textSize = 15f
    if (numeric) e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    val bg = GradientDrawable()
    bg.cornerRadius = dp(12).toFloat()
    bg.setColor(getColor(R.color.bg))
    e.background = bg
    e.setPadding(dp(12), dp(10), dp(12), dp(10))
    return e
}

fun Context.progressBar(value: Float, color: Int = R.color.primary): LinearLayout {
    val track = LinearLayout(this)
    track.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
    val bg = GradientDrawable()
    bg.cornerRadius = dp(5).toFloat()
    bg.setColor(getColor(R.color.chip_bg))
    track.background = bg
    val fill = View(this)
    val pct = value.coerceIn(0f, 1f)
    fill.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, maxOf(pct, 0.001f))
    val fg = GradientDrawable()
    fg.cornerRadius = dp(5).toFloat()
    fg.setColor(getColor(color))
    fg.color = getColor(color)
    fill.background = fg
    val rest = View(this)
    rest.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1f - pct, 0.001f))
    track.addView(fill)
    track.addView(rest)
    return track
}
