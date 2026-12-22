package com.farid.simvoicecall

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.AdapterView

/**
 * Pure-framework UI design system (no AndroidX/Compose bloat).
 * Emerald Business Telephony palette, rounded cards, ripple feedback, 48dp+ touch targets.
 */
object UiKit {
    // Palette — Emerald Executive Telephony
    val BG_CANVAS = Color.parseColor("#EEF3F0")
    val SURFACE = Color.parseColor("#FFFFFF")
    val SURFACE_SUBTLE = Color.parseColor("#F5F9F6")
    val BORDER = Color.parseColor("#D5E2D9")
    val BORDER_FOCUS = Color.parseColor("#15803D")

    val BRAND_DARK = Color.parseColor("#062916")
    val BRAND = Color.parseColor("#14532D")
    val BRAND_MID = Color.parseColor("#166534")
    val PRIMARY = Color.parseColor("#15803D")
    val PRIMARY_SOFT = Color.parseColor("#E3F3EA")
    val PRIMARY_SOFT_TEXT = Color.parseColor("#114B29")

    val CLONE_ACCENT = Color.parseColor("#6D28D9")
    val CLONE_SOFT = Color.parseColor("#F3E8FF")
    val CLONE_TEXT = Color.parseColor("#5B21B6")

    val WARN_BG = Color.parseColor("#FFFBEB")
    val WARN_BORDER = Color.parseColor("#FCD34D")
    val WARN_TEXT = Color.parseColor("#92400E")

    val DANGER = Color.parseColor("#DC2626")
    val DANGER_SOFT = Color.parseColor("#FEE2E2")
    val DANGER_TEXT = Color.parseColor("#991B1B")

    val INFO_BG = Color.parseColor("#EFF6FF")
    val INFO_TEXT = Color.parseColor("#1D4ED8")

    val TEAL = Color.parseColor("#0F766E")
    val TEAL_SOFT = Color.parseColor("#CCFBF1")

    val TEXT_PRIMARY = Color.parseColor("#0B1F14")
    val TEXT_SECONDARY = Color.parseColor("#3E5447")
    val TEXT_MUTED = Color.parseColor("#62786B")

    val CONSOLE_BG = Color.parseColor("#0B1811")
    val CONSOLE_TEXT = Color.parseColor("#A7F3D0")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun rounded(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

    fun gradient(
        startColor: Int,
        endColor: Int,
        radiusPx: Float = 0f,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR
    ): GradientDrawable = GradientDrawable(orientation, intArrayOf(startColor, endColor)).apply {
        cornerRadius = radiusPx
    }

    fun rippleButton(
        fillColor: Int,
        rippleColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(rippleColor),
        rounded(fillColor, radiusPx, strokeColor, strokeWidthPx),
        rounded(Color.WHITE, radiusPx)
    )

    fun inputBackground(ctx: Context): StateListDrawable {
        val r = dp(ctx, 14).toFloat()
        return StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_focused),
                rounded(SURFACE, r, BORDER_FOCUS, dp(ctx, 2))
            )
            addState(
                intArrayOf(),
                rounded(SURFACE_SUBTLE, r, BORDER, dp(ctx, 1))
            )
        }
    }

    /** Crisp white card with rounded corners, hairline border, and refined elevation. */
    fun card(ctx: Context, parent: LinearLayout, marginBottomDp: Int = 14): LinearLayout {
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(SURFACE, dp(ctx, 18).toFloat(), BORDER, dp(ctx, 1))
            setPadding(dp(ctx, 16), dp(ctx, 15), dp(ctx, 16), dp(ctx, 15))
            elevation = dp(ctx, 2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(ctx, marginBottomDp))
            }
        }
        parent.addView(c)
        return c
    }

    /** Styled card header title with optional small subtitle. */
    fun cardTitle(ctx: Context, parent: LinearLayout, title: String, subtitle: String? = null) {
        parent.addView(TextView(ctx).apply {
            text = title
            textSize = 16f
            setTextColor(BRAND)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, if (subtitle != null) dp(ctx, 2) else dp(ctx, 8))
        })
        if (subtitle != null) {
            parent.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13f
                setTextColor(TEXT_MUTED)
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setPadding(0, 0, 0, dp(ctx, 9))
            })
        }
    }

    /** Elevated card header with rounded tinted icon emblem for instant visual hierarchy. */
    fun cardHeader(
        ctx: Context,
        parent: LinearLayout,
        icon: String,
        title: String,
        subtitle: String? = null,
        badgeBg: Int = PRIMARY_SOFT,
        badgeFg: Int = BRAND
    ) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(ctx, 8))
        }
        row.addView(TextView(ctx).apply {
            text = icon
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(badgeFg)
            background = rounded(badgeBg, dp(ctx, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)).apply {
                setMargins(0, 0, dp(ctx, 12), 0)
            }
        })
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(ctx).apply {
            text = title
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(TEXT_PRIMARY)
        })
        if (subtitle != null) {
            col.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 12f
                setTextColor(TEXT_MUTED)
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setPadding(0, dp(ctx, 2), 0, 0)
            })
        }
        row.addView(col)
        parent.addView(row)
    }

    fun bodyText(
        ctx: Context,
        parent: LinearLayout,
        text: String,
        sizeSp: Float = 14f,
        color: Int = TEXT_SECONDARY
    ): TextView {
        val tv = TextView(ctx).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setPadding(0, dp(ctx, 3), 0, dp(ctx, 4))
        }
        parent.addView(tv)
        return tv
    }

    fun divider(ctx: Context, parent: LinearLayout, marginVerticalDp: Int = 8) {
        parent.addView(View(ctx).apply {
            setBackgroundColor(BORDER)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, 1)
            ).apply {
                setMargins(0, dp(ctx, marginVerticalDp), 0, dp(ctx, marginVerticalDp))
            }
        })
    }

    /** Compact status pill badge. */
    fun pill(
        ctx: Context,
        text: String,
        bgColor: Int = PRIMARY_SOFT,
        textColor: Int = PRIMARY_SOFT_TEXT
    ): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(textColor)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(bgColor, dp(ctx, 20).toFloat())
        setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
        gravity = Gravity.CENTER
    }

    /** KPI metric tile with top accent strip used in 2x2 summary grids. */
    fun kpiTile(
        ctx: Context,
        title: String,
        initialValue: String = "0",
        accentColor: Int = PRIMARY
    ): Pair<LinearLayout, TextView> {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(SURFACE, dp(ctx, 16).toFloat(), BORDER, dp(ctx, 1))
            elevation = dp(ctx, 2).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4))
            }
        }
        box.addView(View(ctx).apply {
            background = rounded(accentColor, dp(ctx, 2).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 28), dp(ctx, 4)).apply {
                setMargins(dp(ctx, 14), dp(ctx, 10), 0, 0)
            }
        })
        val valueTv = TextView(ctx).apply {
            text = initialValue
            textSize = 24f
            setTextColor(TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(ctx, 14), dp(ctx, 4), dp(ctx, 14), 0)
        }
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 12f
            setTextColor(TEXT_MUTED)
            setPadding(dp(ctx, 14), dp(ctx, 1), dp(ctx, 14), dp(ctx, 12))
        }
        box.addView(valueTv)
        box.addView(titleTv)
        return box to valueTv
    }

    /** Button variants: primary (solid emerald), tonal (soft emerald), danger (red), outline. */
    enum class BtnStyle { PRIMARY, TONAL, DANGER, DANGER_SOFT, OUTLINE }

    fun button(
        ctx: Context,
        parent: LinearLayout,
        text: String,
        style: BtnStyle = BtnStyle.TONAL,
        weight: Float = 0f,
        onClick: () -> Unit
    ): Button {
        val r = dp(ctx, 12).toFloat()
        val (bg, fg, ripple, stroke) = when (style) {
            BtnStyle.PRIMARY -> Quad(PRIMARY, Color.WHITE, Color.parseColor("#33FFFFFF"), Color.TRANSPARENT)
            BtnStyle.TONAL -> Quad(PRIMARY_SOFT, PRIMARY_SOFT_TEXT, Color.parseColor("#2215803D"), Color.TRANSPARENT)
            BtnStyle.DANGER -> Quad(DANGER, Color.WHITE, Color.parseColor("#33FFFFFF"), Color.TRANSPARENT)
            BtnStyle.DANGER_SOFT -> Quad(DANGER_SOFT, DANGER_TEXT, Color.parseColor("#22DC2626"), Color.TRANSPARENT)
            BtnStyle.OUTLINE -> Quad(SURFACE, TEXT_PRIMARY, Color.parseColor("#18000000"), BORDER)
        }
        val b = Button(ctx).apply {
            this.text = text
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg)
            minHeight = dp(ctx, 48)
            minimumHeight = dp(ctx, 48)
            stateListAnimator = null
            background = rippleButton(bg, ripple, r, stroke, if (stroke != Color.TRANSPARENT) dp(ctx, 1) else 0)
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
            layoutParams = if (weight > 0f) {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
                    setMargins(dp(ctx, 3), dp(ctx, 4), dp(ctx, 3), dp(ctx, 4))
                }
            } else {
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, dp(ctx, 4), 0, dp(ctx, 4))
                }
            }
            setOnClickListener { onClick() }
        }
        parent.addView(b)
        return b
    }

    fun buttonRow(ctx: Context, parent: LinearLayout): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        parent.addView(row)
        return row
    }

    fun field(
        ctx: Context,
        parent: LinearLayout,
        hint: String,
        initial: String = "",
        multiline: Boolean = false,
        password: Boolean = false,
        weight: Float = 0f
    ): EditText {
        val et = EditText(ctx).apply {
            this.hint = hint
            setHintTextColor(TEXT_MUTED)
            setTextColor(TEXT_PRIMARY)
            setText(initial)
            textSize = 15f
            background = inputBackground(ctx)
            setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
            minHeight = dp(ctx, 48)
            if (multiline) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 3
                gravity = Gravity.TOP or Gravity.START
            }
            if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            layoutParams = if (weight > 0f) {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
                    setMargins(dp(ctx, 3), dp(ctx, 4), dp(ctx, 3), dp(ctx, 6))
                }
            } else {
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, dp(ctx, 4), 0, dp(ctx, 6))
                }
            }
        }
        parent.addView(et)
        return et
    }

    fun spinner(
        ctx: Context,
        parent: LinearLayout,
        items: List<String>,
        selected: Int,
        onSelect: (Int) -> Unit
    ): Spinner {
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(SURFACE_SUBTLE, dp(ctx, 12).toFloat(), BORDER, dp(ctx, 1))
            minimumHeight = dp(ctx, 48)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 8), 0, dp(ctx, 4), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(ctx, 4), 0, dp(ctx, 6))
            }
        }
        val sp = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, items)
            setSelection(selected.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    onSelect(pos)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        wrap.addView(sp)
        parent.addView(wrap)
        return sp
    }

    fun check(
        ctx: Context,
        parent: LinearLayout,
        text: String,
        key: String,
        def: Boolean,
        onChange: (Boolean) -> Unit = {}
    ): CheckBox {
        val cb = CheckBox(ctx).apply {
            this.text = text
            textSize = 14f
            setTextColor(TEXT_PRIMARY)
            buttonTintList = ColorStateList.valueOf(PRIMARY)
            minHeight = dp(ctx, 48)
            isChecked = Prefs.getBool(ctx, key, def)
            setOnCheckedChangeListener { _, v ->
                Prefs.putBool(ctx, key, v)
                onChange(v)
            }
            setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4))
        }
        parent.addView(cb)
        return cb
    }

    fun progressBar(ctx: Context, parent: LinearLayout): ProgressBar {
        val pb = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(PRIMARY)
            progressBackgroundTintList = ColorStateList.valueOf(PRIMARY_SOFT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, 10)
            ).apply {
                setMargins(0, dp(ctx, 6), 0, dp(ctx, 8))
            }
        }
        parent.addView(pb)
        return pb
    }

    /** Collapsible warning/info card to keep Home uncluttered. */
    fun collapsibleBanner(
        ctx: Context,
        parent: LinearLayout,
        title: String,
        body: String
    ) {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(WARN_BG, dp(ctx, 14).toFloat(), WARN_BORDER, dp(ctx, 1))
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(ctx, 12))
            }
        }
        val header = TextView(ctx).apply {
            text = "$title  ▾"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(WARN_TEXT)
            minHeight = dp(ctx, 36)
            gravity = Gravity.CENTER_VERTICAL
        }
        val content = TextView(ctx).apply {
            text = body
            textSize = 13f
            setTextColor(WARN_TEXT)
            setLineSpacing(dp(ctx, 3).toFloat(), 1f)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
            visibility = View.GONE
        }
        header.setOnClickListener {
            val open = content.visibility == View.VISIBLE
            content.visibility = if (open) View.GONE else View.VISIBLE
            header.text = if (open) "$title  ▾" else "$title  ▴"
        }
        card.addView(header)
        card.addView(content)
        parent.addView(card)
    }

    /** Horizontal spacer row for flex wrapping style pills */
    fun flowRow(ctx: Context, parent: LinearLayout): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(ctx, 6), 0, dp(ctx, 2))
            }
        }
        parent.addView(row)
        return row
    }

    private data class Quad(val bg: Int, val fg: Int, val ripple: Int, val stroke: Int)
}
