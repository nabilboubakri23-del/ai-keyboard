// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs
import org.json.JSONArray
import org.json.JSONObject

/** A writing style (e.g. "formal, for my boss"). [prompt] is what the model is told. */
data class AiStyle(val name: String, val prompt: String)

/** OpenAI-compatible provider presets. */
data class AiProvider(val id: String, val label: String, val baseUrl: String, val defaultModel: String)

enum class AiMode { FIX, REWRITE, REPLY, EXPAND }

object AiConfig {
    const val PREF_PROVIDER = "ai_provider"
    const val PREF_BASE_URL = "ai_base_url"
    const val PREF_API_KEY = "ai_api_key"
    const val PREF_MODEL = "ai_model"
    const val PREF_STYLES = "ai_styles"
    const val PREF_TONES = "ai_tones"
    const val PREF_LAST_MODE = "ai_last_mode"
    const val PREF_LAST_STYLE = "ai_last_style"
    const val PREF_LAST_TONE = "ai_last_tone"
    const val PREF_LAST_LANG = "ai_last_lang"
    const val PREF_PERSONAL = "ai_personal_note"

    val providers = listOf(
        AiProvider("groq", "Groq (سريع ومجاني)", "https://api.groq.com/openai/v1", "openai/gpt-oss-120b"),
        AiProvider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
        AiProvider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-oss-120b:free"),
        AiProvider("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        AiProvider("custom", "مخصص (OpenAI-compatible)", "", ""),
    )

    val defaultStyles = listOf(
        AiStyle("رسمي (المدير)", "Formal and respectful, suitable for a manager, boss, teacher or any official communication."),
        AiStyle("مهذب", "Polite, warm and courteous, without being stiff."),
        AiStyle("صاحبي", "Casual, relaxed and friendly, like texting a close friend. Slang and emojis are fine."),
        AiStyle("حب", "Romantic, affectionate and loving, a message to a partner or loved one."),
        AiStyle("احترافي (عميل)", "Professional, clear and confident, for a client or customer."),
        AiStyle("مختصر", "As short and direct as possible while keeping the meaning."),
        AiStyle("اعتذار", "Sincere and apologetic."),
    )

    val defaultTones = listOf(
        AiStyle("بدون", ""),
        AiStyle("معصب", "angry and upset, but without insults"),
        AiStyle("حزين", "sad and hurt"),
        AiStyle("مرح", "playful and funny"),
        AiStyle("بارد", "cold and distant"),
        AiStyle("متحمس", "excited and enthusiastic"),
        AiStyle("واثق", "confident and assertive"),
        AiStyle("خجول", "shy and gentle"),
        AiStyle("ساخر", "sarcastic and witty"),
    )

    /** label to instruction for the model; first entry keeps the input language */
    val languages = listOf(
        "نفس اللغة" to "Use exactly the same language, dialect and script as the input text.",
        "الدارجة" to "Write in Moroccan Darija using Arabic script.",
        "Darija (Latin)" to "Write in Moroccan Darija using Latin letters and numbers (Arabizi, e.g. 3, 7, 9).",
        "الفصحى" to "Write in Modern Standard Arabic.",
        "Français" to "Write in French.",
        "English" to "Write in English.",
    )

    private fun p(context: Context): SharedPreferences = context.prefs()

    fun provider(context: Context): AiProvider {
        val id = p(context).getString(PREF_PROVIDER, "groq")
        return providers.firstOrNull { it.id == id } ?: providers.first()
    }

    fun baseUrl(context: Context): String {
        val custom = p(context).getString(PREF_BASE_URL, "")!!.trim()
        return custom.ifEmpty { provider(context).baseUrl }.trimEnd('/')
    }

    fun model(context: Context): String {
        val custom = p(context).getString(PREF_MODEL, "")!!.trim()
        return custom.ifEmpty { provider(context).defaultModel }
    }

    fun apiKey(context: Context): String = p(context).getString(PREF_API_KEY, "")!!.trim()

    fun isConfigured(context: Context) = apiKey(context).isNotEmpty() && baseUrl(context).isNotEmpty() && model(context).isNotEmpty()

    fun personalNote(context: Context): String = p(context).getString(PREF_PERSONAL, "")!!.trim()

    fun styles(context: Context): List<AiStyle> = readList(context, PREF_STYLES) ?: defaultStyles
    fun tones(context: Context): List<AiStyle> = readList(context, PREF_TONES) ?: defaultTones

    fun saveStyles(context: Context, list: List<AiStyle>) = writeList(context, PREF_STYLES, list)
    fun saveTones(context: Context, list: List<AiStyle>) = writeList(context, PREF_TONES, list)

    private fun readList(context: Context, key: String): List<AiStyle>? {
        val s = p(context).getString(key, null) ?: return null
        return runCatching {
            val arr = JSONArray(s)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                AiStyle(o.getString("name"), o.optString("prompt"))
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun writeList(context: Context, key: String, list: List<AiStyle>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("prompt", it.prompt)) }
        p(context).edit { putString(key, arr.toString()) }
    }

    fun getInt(context: Context, key: String, def: Int) = p(context).getInt(key, def)
    fun putInt(context: Context, key: String, value: Int) = p(context).edit { putInt(key, value) }
}
