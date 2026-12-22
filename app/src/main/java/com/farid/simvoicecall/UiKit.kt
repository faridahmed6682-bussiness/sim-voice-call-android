package com.farid.simvoicecall

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView

/**
 * Pure-framework UI design system (no AndroidX/Compose bloat).
 * Supports Light & Dark Emerald Executive Telephony palettes, vector icons,
 * filter chips, search inputs, and a native 7-day bar chart.
 */
object UiKit {
    var isDark: Boolean = false
        private set

    // Dynamic palette — updated via applyTheme(dark)
    var BG_CANVAS = Color.parseColor("#EEF3F0")
    var SURFACE = Color.parseColor("#FFFFFF")
    var SURFACE_SUBTLE = Color.parseColor("#F5F9F6")
    var BORDER = Color.parseColor("#D5E2D9")
    var BORDER_FOCUS = Color.parseColor("#15803D")

    var BRAND_DARK = Color.parseColor("#062916")
    var BRAND = Color.parseColor("#14532D")
    var BRAND_MID = Color.parseColor("#166534")
    var PRIMARY = Color.parseColor("#15803D")
    var PRIMARY_SOFT = Color.parseColor("#E3F3EA")
    var PRIMARY_SOFT_TEXT = Color.parseColor("#114B29")

    var CLONE_ACCENT = Color.parseColor("#6D28D9")
    var CLONE_SOFT = Color.parseColor("#F3E8FF")
    var CLONE_TEXT = Color.parseColor("#5B21B6")

    var WARN_BG = Color.parseColor("#FFFBEB")
    var WARN_BORDER = Color.parseColor("#FCD34D")
    var WARN_TEXT = Color.parseColor("#92400E")

    var DANGER = Color.parseColor("#DC2626")
    var DANGER_SOFT = Color.parseColor("#FEE2E2")
    var DANGER_TEXT = Color.parseColor("#991B1B")

    var INFO_BG = Color.parseColor("#EFF6FF")
    var INFO_TEXT = Color.parseColor("#1D4ED8")

    var TEAL = Color.parseColor("#0F766E")
    var TEAL_SOFT = Color.parseColor("#CCFBF1")

    var TEXT_PRIMARY = Color.parseColor("#0B1F14")
    var TEXT_SECONDARY = Color.parseColor("#3E5447")
    var TEXT_MUTED = Color.parseColor("#62786B")

    var CONSOLE_BG = Color.parseColor("#0B1811")
    var CONSOLE_TEXT = Color.parseColor("#A7F3D0")

    fun applyTheme(dark: Boolean) {
        isDark = dark
        if (!dark) {
            BG_CANVAS = Color.parseColor("#EEF3F0")
            SURFACE = Color.parseColor("#FFFFFF")
            SURFACE_SUBTLE = Color.parseColor("#F5F9F6")
            BORDER = Color.parseColor("#D5E2D9")
            BORDER_FOCUS = Color.parseColor("#15803D")
            BRAND_DARK = Color.parseColor("#062916")
            BRAND = Color.parseColor("#14532D")
            BRAND_MID = Color.parseColor("#166534")
            PRIMARY = Color.parseColor("#15803D")
            PRIMARY_SOFT = Color.parseColor("#E3F3EA")
            PRIMARY_SOFT_TEXT = Color.parseColor("#114B29")
            CLONE_ACCENT = Color.parseColor("#6D28D9")
            CLONE_SOFT = Color.parseColor("#F3E8FF")
            CLONE_TEXT = Color.parseColor("#5B21B6")
            WARN_BG = Color.parseColor("#FFFBEB")
            WARN_BORDER = Color.parseColor("#FCD34D")
            WARN_TEXT = Color.parseColor("#92400E")
            DANGER = Color.parseColor("#DC2626")
            DANGER_SOFT = Color.parseColor("#FEE2E2")
            DANGER_TEXT = Color.parseColor("#991B1B")
            INFO_BG = Color.parseColor("#EFF6FF")
            INFO_TEXT = Color.parseColor("#1D4ED8")
            TEAL = Color.parseColor("#0F766E")
            TEAL_SOFT = Color.parseColor("#CCFBF1")
            TEXT_PRIMARY = Color.parseColor("#0B1F14")
            TEXT_SECONDARY = Color.parseColor("#3E5447")
            TEXT_MUTED = Color.parseColor("#62786B")
            CONSOLE_BG = Color.parseColor("#0B1811")
            CONSOLE_TEXT = Color.parseColor("#A7F3D0")
        } else {
            BG_CANVAS = Color.parseColor("#0A120E")
            SURFACE = Color.parseColor("#121E17")
            SURFACE_SUBTLE = Color.parseColor("#192920")
            BORDER = Color.parseColor("#243A2D")
            BORDER_FOCUS = Color.parseColor("#22C55E")
            BRAND_DARK = Color.parseColor("#050C08")
            BRAND = Color.parseColor("#22C55E")
            BRAND_MID = Color.parseColor("#0F2D1C")
            PRIMARY = Color.parseColor("#16A34A")
            PRIMARY_SOFT = Color.parseColor("#163524")
            PRIMARY_SOFT_TEXT = Color.parseColor("#86EFAC")
            CLONE_ACCENT = Color.parseColor("#7C3AED")
            CLONE_SOFT = Color.parseColor("#291E45")
            CLONE_TEXT = Color.parseColor("#DDD6FE")
            WARN_BG = Color.parseColor("#2B2111")
            WARN_BORDER = Color.parseColor("#854D0E")
            WARN_TEXT = Color.parseColor("#FDE68A")
            DANGER = Color.parseColor("#DC2626")
            DANGER_SOFT = Color.parseColor("#3B1618")
            DANGER_TEXT = Color.parseColor("#FCA5A5")
            INFO_BG = Color.parseColor("#14243D")
            INFO_TEXT = Color.parseColor("#93C5FD")
            TEAL = Color.parseColor("#2DD4BF")
            TEAL_SOFT = Color.parseColor("#103330")
            TEXT_PRIMARY = Color.parseColor("#E6F4EC")
            TEXT_SECONDARY = Color.parseColor("#B5CBBF")
            TEXT_MUTED = Color.parseColor("#86A393")
            CONSOLE_BG = Color.parseColor("#050A07")
            CONSOLE_TEXT = Color.parseColor("#6EE7B7")
        }
    }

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

    fun iconView(ctx: Context, resId: Int, sizeDp: Int = 22, tint: Int = TEXT_PRIMARY): ImageView =
        ImageView(ctx).apply {
            setImageResource(resId)
            imageTintList = ColorStateList.valueOf(tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }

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

    fun card(ctx: Context, parent: LinearLayout, marginBottomDp: Int = 14): LinearLayout {
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(SURFACE, dp(ctx, 18).toFloat(), BORDER, dp(ctx, 1))
            setPadding(dp(ctx, 16), dp(ctx, 15), dp(ctx, 16), dp(ctx, 15))
            elevation = if (isDark) 0f else dp(ctx, 2).toFloat()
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

    /** Elevated card header with crisp tinted icon emblem (string glyph or vector drawable). */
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

    fun cardHeaderIcon(
        ctx: Context,
        parent: LinearLayout,
        iconRes: Int,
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
        val box = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            background = rounded(badgeBg, dp(ctx, 12).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)).apply {
                setMargins(0, 0, dp(ctx, 12), 0)
            }
        }
        box.addView(iconView(ctx, iconRes, 21, badgeFg))
        row.addView(box)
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

    /** Scrollable filter chip with comfortable touch height. */
    fun filterChip(
        ctx: Context,
        text: String,
        selected: Boolean,
        onClick: () -> Unit
    ): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 12.5f
        typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextColor(if (selected) Color.WHITE else TEXT_SECONDARY)
        background = rippleButton(
            if (selected) PRIMARY else SURFACE_SUBTLE,
            Color.parseColor("#2215803D"),
            dp(ctx, 20).toFloat(),
            if (selected) PRIMARY else BORDER,
            dp(ctx, 1)
        )
        gravity = Gravity.CENTER
        minHeight = dp(ctx, 40)
        setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(ctx, 4), dp(ctx, 6), dp(ctx, 4)) }
        setOnClickListener { onClick() }
    }

    /** Clean search bar with vector magnifier icon. */
    fun searchBox(
        ctx: Context,
        parent: LinearLayout,
        hint: String,
        onQuery: (String) -> Unit
    ): EditText {
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(SURFACE_SUBTLE, dp(ctx, 14).toFloat(), BORDER, dp(ctx, 1))
            setPadding(dp(ctx, 12), 0, dp(ctx, 8), 0)
            minimumHeight = dp(ctx, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(ctx, 4), 0, dp(ctx, 6)) }
        }
        wrap.addView(iconView(ctx, R.drawable.ic_search, 18, TEXT_MUTED))
        val et = EditText(ctx).apply {
            this.hint = hint
            setHintTextColor(TEXT_MUTED)
            setTextColor(TEXT_PRIMARY)
            textSize = 14f
            background = null
            isSingleLine = true
            setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 8), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { onQuery(s?.toString() ?: "") }
            })
        }
        wrap.addView(et)
        parent.addView(wrap)
        return et
    }

    fun kpiTile(
        ctx: Context,
        title: String,
        initialValue: String = "0",
        accentColor: Int = PRIMARY
    ): Pair<LinearLayout, TextView> {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(SURFACE, dp(ctx, 16).toFloat(), BORDER, dp(ctx, 1))
            elevation = if (isDark) 0f else dp(ctx, 2).toFloat()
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
            BtnStyle.OUTLINE -> Quad(SURFACE, TEXT_PRIMARY, Color.parseColor("#22888888"), BORDER)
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

    /** Lightweight native Canvas 7-day call chart (no external charting library). */
    class MiniBarChartView(ctx: Context) : View(ctx) {
        private var points: List<DailyHistoryPoint> = emptyList()
        private val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val callPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ansPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val aiPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val rect = RectF()

        fun setData(data: List<DailyHistoryPoint>) {
            points = data
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val data = points
            if (data.isEmpty()) return
            val w = width.toFloat()
            val h = height.toFloat()
            val d = resources.displayMetrics.density
            val topPad = 20f * d
            val bottomPad = 24f * d
            val chartH = (h - topPad - bottomPad).coerceAtLeast(10f)
            val maxVal = data.maxOfOrNull { maxOf(it.calls, it.answered, it.aiCalls) }?.coerceAtLeast(1) ?: 1

            barBgPaint.color = BORDER
            callPaint.color = PRIMARY
            ansPaint.color = TEAL
            aiPaint.color = CLONE_ACCENT
            textPaint.color = TEXT_MUTED
            textPaint.textSize = 10.5f * d

            val slotW = w / data.size
            val barW = (slotW * 0.22f).coerceIn(5f * d, 14f * d)
            val gap = 2f * d
            val radius = 3f * d

            data.forEachIndexed { idx, p ->
                val cx = slotW * idx + slotW / 2f
                val base = topPad + chartH

                // Subtle background guide bar
                rect.set(cx - barW * 1.6f, topPad, cx + barW * 1.6f, base)
                canvas.drawRoundRect(rect, radius, radius, barBgPaint)

                // Calls bar
                val hCalls = if (p.calls > 0) (p.calls.toFloat() / maxVal * chartH).coerceAtLeast(4f * d) else 0f
                if (hCalls > 0f) {
                    rect.set(cx - barW * 1.5f - gap, base - hCalls, cx - barW * 0.5f - gap, base)
                    canvas.drawRoundRect(rect, radius, radius, callPaint)
                }
                // Answered bar
                val hAns = if (p.answered > 0) (p.answered.toFloat() / maxVal * chartH).coerceAtLeast(4f * d) else 0f
                if (hAns > 0f) {
                    rect.set(cx - barW * 0.5f, base - hAns, cx + barW * 0.5f, base)
                    canvas.drawRoundRect(rect, radius, radius, ansPaint)
                }
                // AI Calls bar
                val hAi = if (p.aiCalls > 0) (p.aiCalls.toFloat() / maxVal * chartH).coerceAtLeast(4f * d) else 0f
                if (hAi > 0f) {
                    rect.set(cx + barW * 0.5f + gap, base - hAi, cx + barW * 1.5f + gap, base)
                    canvas.drawRoundRect(rect, radius, radius, aiPaint)
                }

                // Total label above bar
                val tot = p.calls + p.aiCalls
                if (tot > 0) {
                    textPaint.color = TEXT_SECONDARY
                    canvas.drawText(tot.toString(), cx, topPad - 5f * d, textPaint)
                }
                // Day label
                textPaint.color = TEXT_MUTED
                canvas.drawText(p.label, cx, h - 6f * d, textPaint)
            }
        }
    }

    private data class Quad(val bg: Int, val fg: Int, val ripple: Int, val stroke: Int)
}
