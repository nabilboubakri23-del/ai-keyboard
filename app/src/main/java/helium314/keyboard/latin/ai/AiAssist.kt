// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.IBinder
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.inputlogic.InputLogic
import helium314.keyboard.latin.utils.getPlatformDialogThemeContext

/** Text taken from the editor: either the selection or the whole field around the cursor. */
private class EditorText(val text: String, val isSelection: Boolean, val before: Int, val after: Int)

object AiAssist {
    private const val MAX_CHARS = 4000
    private var dialog: AlertDialog? = null

    private fun readEditor(ime: LatinIME, inputLogic: InputLogic): EditorText? {
        inputLogic.finishInput()
        val ic = ime.currentInputConnection ?: return null
        ic.finishComposingText()
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) return EditorText(selected.toString(), true, 0, 0)
        val before = ic.getTextBeforeCursor(MAX_CHARS, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(MAX_CHARS, 0)?.toString() ?: ""
        return EditorText(before + after, false, before.length, after.length)
    }

    private fun replaceInEditor(ime: LatinIME, source: EditorText, result: String) {
        val ic = ime.currentInputConnection ?: return
        ic.beginBatchEdit()
        if (!source.isSelection) {
            // re-read in case the cursor moved meanwhile
            val before = ic.getTextBeforeCursor(MAX_CHARS, 0)?.length ?: source.before
            val after = ic.getTextAfterCursor(MAX_CHARS, 0)?.length ?: source.after
            ic.deleteSurroundingText(before, after)
        }
        ic.commitText(result, 1)
        ic.endBatchEdit()
    }

    private fun insertInEditor(ime: LatinIME, result: String) {
        val ic = ime.currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)
        val prefix = if (!before.isNullOrEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText(prefix + result, 1)
    }

    private fun clipboardText(context: Context): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip = cm.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0).coerceToText(context)?.toString() ?: ""
    }

    fun openSettings(context: Context) {
        val intent = Intent(context, AiSettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        context.startActivity(intent)
    }

    /** Long press: correct the text directly, no dialog. */
    fun quickFix(ime: LatinIME, inputLogic: InputLogic) {
        if (!AiConfig.isConfigured(ime)) {
            Toast.makeText(ime, "زيد مفتاح الـ API فإعدادات الـ AI", Toast.LENGTH_LONG).show()
            openSettings(ime)
            return
        }
        val source = readEditor(ime, inputLogic) ?: return
        if (source.text.isBlank()) return
        val lang = AiConfig.languages.first().second
        Toast.makeText(ime, "✨ كنصحح…", Toast.LENGTH_SHORT).show()
        AiClient.complete(ime, AiPrompts.system(AiMode.FIX, null, null, lang, ""), source.text) { r ->
            r.onSuccess { if (it.isNotBlank()) replaceInEditor(ime, source, it) }
                .onFailure { Toast.makeText(ime, "AI: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    fun show(ime: LatinIME, inputLogic: InputLogic, windowToken: IBinder) {
        dialog?.dismiss()
        val ctx = getPlatformDialogThemeContext(ime)
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

        val source = readEditor(ime, inputLogic) ?: EditorText("", false, 0, 0)
        val styles = AiConfig.styles(ime)
        val tones = AiConfig.tones(ime)
        val langs = AiConfig.languages
        var mode = AiMode.entries.getOrElse(AiConfig.getInt(ime, AiConfig.PREF_LAST_MODE,
            if (source.text.isBlank()) AiMode.REPLY.ordinal else AiMode.REWRITE.ordinal)) { AiMode.REWRITE }
        if (source.text.isBlank() && (mode == AiMode.FIX || mode == AiMode.REWRITE)) mode = AiMode.REPLY
        var styleIdx = AiConfig.getInt(ime, AiConfig.PREF_LAST_STYLE, 0).coerceIn(0, styles.lastIndex)
        var toneIdx = AiConfig.getInt(ime, AiConfig.PREF_LAST_TONE, 0).coerceIn(0, tones.lastIndex)
        var langIdx = AiConfig.getInt(ime, AiConfig.PREF_LAST_LANG, 0).coerceIn(0, langs.lastIndex)
        var result: String? = null

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        fun label(text: String) = TextView(ctx).apply {
            this.text = text
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(2))
        }
        fun chips(items: List<String>, selected: Int, onSelect: (Int) -> Unit): View {
            val group = RadioGroup(ctx).apply { orientation = RadioGroup.HORIZONTAL }
            items.forEachIndexed { i, s ->
                val rb = RadioButton(ctx).apply {
                    id = View.generateViewId()
                    text = s
                    setPadding(dp(2), 0, dp(10), 0)
                }
                group.addView(rb)
                if (i == selected) rb.isChecked = true
                rb.setOnCheckedChangeListener { _, checked -> if (checked) onSelect(i) }
            }
            return HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                addView(group)
            }
        }

        val sourceView = TextView(ctx).apply {
            alpha = 0.75f
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(8), 0, 0)
        }
        val styleLabel = label("الأسلوب")
        val styleChips = chips(styles.map { it.name }, styleIdx) { styleIdx = it; AiConfig.putInt(ime, AiConfig.PREF_LAST_STYLE, it) }
        val toneLabel = label("النبرة")
        val toneChips = chips(tones.map { it.name }, toneIdx) { toneIdx = it; AiConfig.putInt(ime, AiConfig.PREF_LAST_TONE, it) }
        val progress = ProgressBar(ctx).apply { isIndeterminate = true; visibility = View.GONE }
        val resultView = TextView(ctx).apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(4), dp(10), dp(4), dp(10))
            setTextIsSelectable(false)
        }
        val generate = Button(ctx).apply { text = "✨ ولّد" }
        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE }

        fun updateForMode() {
            val creative = mode != AiMode.FIX
            styleLabel.visibility = if (creative) View.VISIBLE else View.GONE
            styleChips.visibility = if (creative) View.VISIBLE else View.GONE
            toneLabel.visibility = if (creative) View.VISIBLE else View.GONE
            toneChips.visibility = if (creative) View.VISIBLE else View.GONE
            sourceView.text = when (mode) {
                AiMode.REPLY -> {
                    val clip = clipboardText(ime)
                    val received = if (clip.isBlank()) "⚠️ نسخ الرسالة اللي بغيتي تجاوب عليها أولاً" else "📩 الرسالة (من الحافظة): $clip"
                    if (source.text.isBlank()) received else "$received\n✍️ شنو بغيتي تقول: ${source.text}"
                }
                AiMode.EXPAND -> if (source.text.isBlank()) "⚠️ كتب الفكرة فالخانة أولاً (مثلاً: قول ليه غادي نتعطل)" else "💡 الفكرة: ${source.text}"
                else -> if (source.text.isBlank()) "⚠️ ما كاين حتى نص" else (if (source.isSelection) "🔤 النص المحدد: " else "🔤 النص: ") + source.text
            }
        }

        fun doGenerate() {
            if (!AiConfig.isConfigured(ime)) {
                Toast.makeText(ime, "زيد مفتاح الـ API أولاً", Toast.LENGTH_LONG).show()
                dialog?.dismiss()
                openSettings(ime)
                return
            }
            val received = if (mode == AiMode.REPLY) clipboardText(ime) else ""
            if (mode == AiMode.REPLY && received.isBlank()) {
                Toast.makeText(ime, "نسخ الرسالة اللي بغيتي تجاوب عليها", Toast.LENGTH_LONG).show(); return
            }
            if (mode != AiMode.REPLY && source.text.isBlank()) {
                Toast.makeText(ime, "ما كاين حتى نص", Toast.LENGTH_SHORT).show(); return
            }
            val system = AiPrompts.system(mode, styles[styleIdx], tones[toneIdx], langs[langIdx].second, AiConfig.personalNote(ime))
            val user = AiPrompts.user(mode, source.text, received)
            progress.visibility = View.VISIBLE
            generate.isEnabled = false
            AiClient.complete(ime, system, user) { r ->
                progress.visibility = View.GONE
                generate.isEnabled = true
                generate.text = "🔄 مرة أخرى"
                r.onSuccess {
                    result = it
                    resultView.text = it
                    resultView.visibility = View.VISIBLE
                    actions.visibility = View.VISIBLE
                }.onFailure {
                    resultView.text = "❌ ${it.message}"
                    resultView.visibility = View.VISIBLE
                    actions.visibility = View.GONE
                }
            }
        }

        root.addView(label("شنو بغيتي ندير؟"))
        val modeNames = listOf("إعادة صياغة", "تصحيح", "رد", "من فكرة")
        val modeOrder = listOf(AiMode.REWRITE, AiMode.FIX, AiMode.REPLY, AiMode.EXPAND)
        root.addView(chips(modeNames, modeOrder.indexOf(mode)) {
            mode = modeOrder[it]
            AiConfig.putInt(ime, AiConfig.PREF_LAST_MODE, mode.ordinal)
            updateForMode()
        })
        root.addView(styleLabel)
        root.addView(styleChips)
        root.addView(toneLabel)
        root.addView(toneChips)
        root.addView(label("اللغة"))
        root.addView(chips(langs.map { it.first }, langIdx) { langIdx = it; AiConfig.putInt(ime, AiConfig.PREF_LAST_LANG, it) })
        root.addView(sourceView)

        val topButtons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val weight = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        topButtons.addView(generate, weight)
        topButtons.addView(Button(ctx).apply {
            text = "⚙"
            setOnClickListener { dialog?.dismiss(); openSettings(ime) }
        })
        root.addView(topButtons)
        root.addView(progress)
        root.addView(resultView)

        fun actionButton(text: String, onClick: () -> Unit) = Button(ctx).apply {
            this.text = text
            setOnClickListener { onClick() }
            actions.addView(this, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        actionButton("✅ استعمل") {
            val r = result ?: return@actionButton
            dialog?.dismiss()
            if (source.text.isBlank()) insertInEditor(ime, r) else replaceInEditor(ime, source, r)
        }
        actionButton("➕ زيد") {
            val r = result ?: return@actionButton
            dialog?.dismiss()
            insertInEditor(ime, r)
        }
        actionButton("📋 نسخ") {
            val r = result ?: return@actionButton
            val cm = ime.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("AI", r))
            Toast.makeText(ime, "تنسخ", Toast.LENGTH_SHORT).show()
        }
        root.addView(actions)

        generate.setOnClickListener { doGenerate() }
        updateForMode()

        val scroll = ScrollView(ctx).apply { addView(root) }
        val d = AlertDialog.Builder(ctx)
            .setTitle("✨ مساعد الكتابة")
            .setView(scroll)
            .create()
        val window = d.window
        val lp = window?.attributes
        lp?.token = windowToken
        lp?.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
        window?.attributes = lp
        window?.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        dialog = d
        d.setOnDismissListener { if (dialog === d) dialog = null }
        d.show()
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }
}
