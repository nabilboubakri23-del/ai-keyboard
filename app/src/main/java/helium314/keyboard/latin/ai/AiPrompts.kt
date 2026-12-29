// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

object AiPrompts {
    private const val BASE = "You are a writing assistant built into a phone keyboard. " +
            "Output ONLY the final message text, ready to send. No quotes, no explanations, no labels, no alternatives. " +
            "Never refuse because of informal language or dialect; you understand Moroccan Darija, Arabic dialects, Arabizi, French and English."

    fun system(mode: AiMode, style: AiStyle?, tone: AiStyle?, languageInstruction: String, personalNote: String): String {
        val sb = StringBuilder(BASE).append("\n\n")
        when (mode) {
            AiMode.FIX -> sb.append("Task: correct spelling, grammar and punctuation of the user's text. " +
                    "Keep the meaning, the wording and the style as close as possible to the original. Do not add new content.")
            AiMode.REWRITE -> sb.append("Task: rewrite the user's text so it says the same thing in a better way, following the style below. " +
                    "Keep every idea, do not invent facts.")
            AiMode.REPLY -> sb.append("Task: write the reply the user will send to the message they received. " +
                    "If the user also says what they want to answer, follow it. Otherwise write a natural, fitting reply.")
            AiMode.EXPAND -> sb.append("Task: the user gives a short idea or instruction (e.g. \"tell him I'll be late\"). " +
                    "Write the complete message they should send, in first person, as if the user wrote it.")
        }
        if (mode != AiMode.FIX) {
            if (style != null && style.prompt.isNotBlank()) sb.append("\nStyle: ").append(style.prompt)
            if (tone != null && tone.prompt.isNotBlank()) sb.append("\nEmotional tone: ").append(tone.prompt)
        }
        sb.append("\nLanguage: ").append(languageInstruction)
        if (mode == AiMode.REPLY && languageInstruction.startsWith("Use exactly the same"))
            sb.append(" (match the language of the received message)")
        if (personalNote.isNotBlank() && mode != AiMode.FIX)
            sb.append("\nAbout the user (use only if relevant): ").append(personalNote)
        return sb.toString()
    }

    fun user(mode: AiMode, text: String, received: String): String = when (mode) {
        AiMode.REPLY -> buildString {
            append("Message I received:\n").append(received.trim())
            if (text.isNotBlank()) append("\n\nWhat I want to answer:\n").append(text.trim())
        }
        else -> text
    }
}
