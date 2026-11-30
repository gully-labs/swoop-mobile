package xyz.swoopads.sdk

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView

/**
 * The label row every unit carries: "Sponsored" (or "From Gully Labs") + Why this ad? + Hide + Report, 48 dp tall targets.
 * Native ads: put this view inside your ad layout. An impression is only counted while it is attached and shown.
 */
class SwoopChoicesView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private val label = TextView(context)
    internal var card: AdCard? = null
    internal var onHide: (() -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        label.setTypeface(label.typeface, Typeface.BOLD)
        label.text = "Sponsored"
        addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(button("Why this ad?") { why() })
        addView(button("Hide") { hide() })
        addView(button("Report") { report(it) })
    }

    internal fun bind(c: AdCard) {
        card = c
        label.text = if (c.promoted) "${c.label} · Promoted" else c.label
        contentDescription = label.text
    }

    private fun button(text: String, onClick: (Button) -> Unit) = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
        this.text = text
        isAllCaps = false
        minHeight = dp(48)
        minimumHeight = dp(48)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setOnClickListener { onClick(this) }
    }

    private fun why() {
        val c = card ?: return
        AlertDialog.Builder(context).setTitle("Why this ad?").setMessage(c.why).setPositiveButton("OK", null).show()
    }

    private fun hide() {
        val c = card ?: return
        Swoop.beacon(c.hide, Contract.hideBody(c.id))
        onHide?.invoke()
    }

    private fun report(anchor: Button) {
        val c = card ?: return
        val menu = PopupMenu(context, anchor)
        Rules.REPORT_REASONS.forEachIndexed { i, (_, text) -> menu.menu.add(0, i, i, text) }
        menu.menu.add(0, 99, 99, "More to say…")
        menu.setOnMenuItemClickListener { item ->
            if (item.itemId == 99) Swoop.openExternal(context, Contract.reportPage(c.id))
            else {
                Swoop.beacon(c.report, Contract.reportBody(c.id, Rules.REPORT_REASONS[item.itemId].first))
                onHide?.invoke()
            }
            true
        }
        menu.show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
