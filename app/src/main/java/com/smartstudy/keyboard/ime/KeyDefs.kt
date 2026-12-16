package com.smartstudy.keyboard.ime

enum class KeyType { CHAR, SPACE, DELETE, ENTER, SHIFT, LANG, SYMBOLS, CLIP }

data class KeyDef(
    val type: KeyType,
    val label: String,
    val text: String = "",
    val weight: Float = 1f,
    val accent: Boolean = false
)

enum class LayoutMode { LETTERS, SYMBOLS }

object KeyboardLayouts {

    private val AR_DIGITS = listOf("١","٢","٣","٤","٥","٦","٧","٨","٩","٠")
    private val EN_DIGITS = listOf("1","2","3","4","5","6","7","8","9","0")

    private val AR_ROW1 = listOf("ض","ص","ث","ق","ف","غ","ع","ه","خ","ح","ج","د")
    private val AR_ROW2 = listOf("ش","س","ي","ب","ل","ا","ت","ن","م","ك","ط")
    private val AR_ROW3 = listOf("ئ","ء","ؤ","ر","لا","ى","ة","و","ز","ظ")

    private val EN_ROW1 = listOf("q","w","e","r","t","y","u","i","o","p")
    private val EN_ROW2 = listOf("a","s","d","f","g","h","j","k","l")
    private val EN_ROW3 = listOf("z","x","c","v","b","n","m")

    private val SYM_ROW1 = listOf("!","@","#","$","%","^","&","*","(",")")
    private val SYM_ROW2 = listOf("-","_","=","+","[","]","{","}","\\","/")
    private val SYM_ROW3 = listOf("<",">","\"","'",";",":","~","`","|")

    fun rows(mode: LayoutMode, langAr: Boolean, shift: Boolean): List<List<KeyDef>> =
        if (mode == LayoutMode.SYMBOLS) symbolRows() else letterRows(langAr, shift)

    private fun charKeys(labels: List<String>, shift: Boolean, langAr: Boolean): List<KeyDef> =
        labels.map {
            val shown = if (shift && !langAr) it.uppercase() else it
            KeyDef(KeyType.CHAR, shown, shown)
        }

    private fun letterRows(langAr: Boolean, shift: Boolean): List<List<KeyDef>> {
        val digits = if (langAr && shift) AR_DIGITS else EN_DIGITS
        val row0 = charKeys(digits, shift, langAr).toMutableList()
        row0.add(KeyDef(KeyType.CLIP, "📋", weight = 1.35f, accent = true))
        val row1 = charKeys(if (langAr) AR_ROW1 else EN_ROW1, shift, langAr)
        val row2 = charKeys(if (langAr) AR_ROW2 else EN_ROW2, shift, langAr)
        val row3 = mutableListOf(KeyDef(KeyType.SHIFT, if (shift) "⇧" else "⇧", weight = 1.5f, accent = true))
        row3.addAll(charKeys(if (langAr) AR_ROW3 else EN_ROW3, shift, langAr))
        row3.add(KeyDef(KeyType.DELETE, "⌫", weight = 1.5f, accent = true))
        val commaLabel = if (langAr) "،" else ","
        val row4 = listOf(
            KeyDef(KeyType.SYMBOLS, "؟123", weight = 1.4f, accent = true),
            KeyDef(KeyType.LANG, if (langAr) "EN" else "ع", weight = 1.2f, accent = true),
            KeyDef(KeyType.CHAR, commaLabel, commaLabel, weight = 1f),
            KeyDef(KeyType.SPACE, "", weight = 4.6f),
            KeyDef(KeyType.CHAR, ".", ".", weight = 1f),
            KeyDef(KeyType.ENTER, "⏎", weight = 1.8f, accent = true)
        )
        return listOf(row0, row1, row2, row3, row4)
    }

    private fun symbolRows(): List<List<KeyDef>> {
        val row0 = charKeys(EN_DIGITS, false, false).toMutableList()
        row0.add(KeyDef(KeyType.CLIP, "📋", weight = 1.35f, accent = true))
        val row1 = charKeys(SYM_ROW1, false, false)
        val row2 = charKeys(SYM_ROW2, false, false)
        val row3 = charKeys(SYM_ROW3, false, false).toMutableList()
        row3.add(KeyDef(KeyType.DELETE, "⌫", weight = 1.5f, accent = true))
        val row4 = listOf(
            KeyDef(KeyType.SYMBOLS, "ABC", weight = 1.4f, accent = true),
            KeyDef(KeyType.LANG, "ع/EN", weight = 1.2f, accent = true),
            KeyDef(KeyType.CHAR, ",", ",", weight = 1f),
            KeyDef(KeyType.SPACE, "", weight = 4.6f),
            KeyDef(KeyType.CHAR, ".", ".", weight = 1f),
            KeyDef(KeyType.ENTER, "⏎", weight = 1.8f, accent = true)
        )
        return listOf(row0, row1, row2, row3, row4)
    }
}
