// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs

class AiSettingsActivity : Activity() {
    private lateinit var root: LinearLayout
    private val styleRows = mutableListOf<Pair<EditText, EditText>>()
    private val toneRows = mutableListOf<Pair<EditText, EditText>>()

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "إعدادات الـ AI"
        val prefs = prefs()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        setContentView(ScrollView(this).apply { addView(root); fitsSystemWindows = true })

        header("✨ مساعد الكتابة")
        note("فالكيبورد، ضغط على زر ✨ فالشريط اللي فوق الحروف باش تحل المساعد (إعادة صياغة، تصحيح، رد، من فكرة).\n" +
                "ضغطة طويلة على ✨ = تصحيح مباشر بلا ما يتحل المساعد.\n" +
                "للرد: نسخ الرسالة اللي وصلاتك، ومن بعد اختار «رد».\n" +
                "النص كيتصيفط للـ AI غير ملي كتضغط على الزر.")

        header("المزوّد")
        val providerGroup = RadioGroup(this)
        val current = AiConfig.provider(this)
        val baseUrl = edit("Base URL", AiConfig.PREF_BASE_URL)
        val model = edit("Model", AiConfig.PREF_MODEL)
        AiConfig.providers.forEach { p ->
            val rb = RadioButton(this).apply { id = View.generateViewId(); text = p.label }
            providerGroup.addView(rb)
            if (p.id == current.id) rb.isChecked = true
            rb.setOnCheckedChangeListener { _, checked ->
                if (!checked) return@setOnCheckedChangeListener
                prefs.edit { putString(AiConfig.PREF_PROVIDER, p.id) }
                baseUrl.hint = p.baseUrl.ifEmpty { "https://.../v1" }
                model.hint = p.defaultModel.ifEmpty { "model name" }
            }
        }
        root.addView(providerGroup)
        baseUrl.hint = current.baseUrl.ifEmpty { "https://.../v1" }
        model.hint = current.defaultModel.ifEmpty { "model name" }

        label("مفتاح الـ API")
        val apiKey = edit("API key", AiConfig.PREF_API_KEY).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        root.addView(apiKey)
        note("Groq: console.groq.com/keys  •  Gemini: aistudio.google.com/apikey")
        label("Base URL (خليه خاوي للافتراضي)")
        root.addView(baseUrl)
        label("الموديل (خليه خاوي للافتراضي)")
        root.addView(model)

        header("عليك (اختياري)")
        note("معلومات كيستعملها الـ AI فالرد ومن فكرة، مثلاً: سميتي نبيل، كنكتب بالدارجة، ما كنستعملش بزاف ديال الإيموجي.")
        val personal = edit("…", AiConfig.PREF_PERSONAL).apply {
            isSingleLine = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        root.addView(personal)

        header("الأساليب")
        note("كل أسلوب عندو سمية ووصف كيفهمو الـ AI (بأي لغة).")
        val stylesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(stylesBox)
        AiConfig.styles(this).forEach { addRow(stylesBox, styleRows, it) }
        root.addView(Button(this).apply { text = "+ أسلوب جديد"; setOnClickListener { addRow(stylesBox, styleRows, AiStyle("", "")) } })

        header("النبرات")
        note("النبرة كتزاد على الأسلوب، مثلاً: حب + معصب.")
        val tonesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(tonesBox)
        AiConfig.tones(this).forEach { addRow(tonesBox, toneRows, it) }
        root.addView(Button(this).apply { text = "+ نبرة جديدة"; setOnClickListener { addRow(tonesBox, toneRows, AiStyle("", "")) } })

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
        val w = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        buttons.addView(Button(this).apply {
            text = "💾 حفظ"
            setOnClickListener {
                save(apiKey, baseUrl, model, personal)
                Toast.makeText(this@AiSettingsActivity, "تحفظ ✅", Toast.LENGTH_SHORT).show()
            }
        }, w)
        buttons.addView(Button(this).apply {
            text = "🧪 جرّب"
            setOnClickListener {
                save(apiKey, baseUrl, model, personal)
                isEnabled = false
                AiClient.complete(this@AiSettingsActivity, AiPrompts.system(AiMode.REWRITE, AiConfig.styles(context).firstOrNull(), null,
                    AiConfig.languages.first().second, ""), "سلام، بغيت نعرف واش الخدمة وجدات") { r ->
                    isEnabled = true
                    val msg = r.fold({ "✅ $it" }, { "❌ ${it.message}" })
                    Toast.makeText(this@AiSettingsActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }, w)
        buttons.addView(Button(this).apply {
            text = "↺ الافتراضي"
            setOnClickListener {
                prefs.edit { remove(AiConfig.PREF_STYLES); remove(AiConfig.PREF_TONES) }
                recreate()
            }
        }, w)
        root.addView(buttons)
    }

    private fun save(apiKey: EditText, baseUrl: EditText, model: EditText, personal: EditText) {
        prefs().edit {
            putString(AiConfig.PREF_API_KEY, apiKey.text.toString().trim())
            putString(AiConfig.PREF_BASE_URL, baseUrl.text.toString().trim())
            putString(AiConfig.PREF_MODEL, model.text.toString().trim())
            putString(AiConfig.PREF_PERSONAL, personal.text.toString().trim())
        }
        val styles = styleRows.map { AiStyle(it.first.text.toString().trim(), it.second.text.toString().trim()) }.filter { it.name.isNotEmpty() }
        val tones = toneRows.map { AiStyle(it.first.text.toString().trim(), it.second.text.toString().trim()) }.filter { it.name.isNotEmpty() }
        if (styles.isNotEmpty()) AiConfig.saveStyles(this, styles)
        if (tones.isNotEmpty()) AiConfig.saveTones(this, tones)
    }

    private fun addRow(box: LinearLayout, rows: MutableList<Pair<EditText, EditText>>, style: AiStyle) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val name = EditText(this).apply { setText(style.name); hint = "السمية"; isSingleLine = true }
        val desc = EditText(this).apply { setText(style.prompt); hint = "الوصف للـ AI"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f) }
        val pair = name to desc
        line.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(Button(this).apply {
            text = "🗑"
            setOnClickListener { box.removeView(row); rows.remove(pair) }
        })
        row.addView(line)
        row.addView(desc)
        box.addView(row)
        rows.add(pair)
    }

    private fun header(text: String) = root.addView(TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(18), 0, dp(4))
    })

    private fun label(text: String) = root.addView(TextView(this).apply {
        this.text = text
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(10), 0, 0)
    })

    private fun note(text: String) = root.addView(TextView(this).apply {
        this.text = text
        alpha = 0.75f
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    })

    private fun edit(hint: String, pref: String) = EditText(this).apply {
        this.hint = hint
        setText(prefs().getString(pref, ""))
        isSingleLine = true
    }
}
