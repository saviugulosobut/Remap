package com.saviu.remap

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.text.Normalizer

/** IME sem teclado na tela: so traduz as teclas do teclado fisico para ABNT2. */
class RemapIme : InputMethodService() {

    /** Acento pendente (tecla morta) */
    private class Dead(val mark: Char, val alone: String, val vowels: String)

    private val acute = Dead('\u0301', "´", "aeiouAEIOU")
    private val grave = Dead('\u0300', "`", "aeiouAEIOU")
    private val tilde = Dead('\u0303', "~", "aonAON")
    private val circumflex = Dead('\u0302', "^", "aeiouAEIOU")
    private val diaeresis = Dead('\u0308', "¨", "aeiouAEIOU")

    private var pending: Dead? = null
    private val consumed = HashSet<Int>()

    /** Sem campo de texto = jogo (ex.: Minecraft). */
    private val inGame: Boolean
        get() = (currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return false
    }

    override fun onShowInputRequested(flags: Int, configChange: Boolean) = false

    override fun onEvaluateFullscreenMode() = false

    override fun onFinishInput() {
        super.onFinishInput()
        pending = null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handle(keyCode, event)) {
            consumed.add(keyCode)
            return true
        }
        consumed.remove(keyCode)
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (consumed.remove(keyCode)) true else super.onKeyUp(keyCode, event)

    private fun handle(keyCode: Int, event: KeyEvent): Boolean {
        val scan = event.scanCode
        // scanCode 0 = evento virtual (inclusive os que este app envia)
        if (scan == 0 || KeyEvent.isModifierKey(keyCode)) return false

        val prefs = getSharedPreferences("remap", MODE_PRIVATE)
        val learn = prefs.getString("learn", null)
        // No jogo nao grava nada a cada tecla, para nao engasgar.
        if (!inGame) {
            prefs.edit().putString("last", "${KeyEvent.keyCodeToString(keyCode)}  keyCode=$keyCode  scanCode=$scan").apply()
            if (learn != null) {
                prefs.edit().putInt(learn, scan).remove("learn").apply()
                return true
            }
        }

        if (currentInputConnection == null) return false
        if (event.isCtrlPressed || event.isMetaPressed) return false

        val altGr = event.metaState and KeyEvent.META_ALT_RIGHT_ON != 0
        if (event.metaState and KeyEvent.META_ALT_LEFT_ON != 0) return false
        val shift = event.isShiftPressed

        if (pending != null) {
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                pending = null
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
                pending = null
                return false
            }
        }

        val dead: Dead? = when {
            altGr -> null
            scan == prefs.getInt("acute", 26) -> if (shift) grave else acute
            scan == prefs.getInt("tilde", 40) -> if (shift) circumflex else tilde
            scan == 7 && shift -> diaeresis
            else -> null
        }
        if (dead != null) {
            val old = pending
            if (old != null) {
                emit(old.alone)
                pending = if (old === dead) null else dead
            } else {
                pending = dead
            }
            return true
        }

        val mapped = if (altGr) altGrChar(scan) else abnt2Char(scan, shift, event.isCapsLockOn)
        val original = event.unicodeChar.let { if (it > 0) String(Character.toChars(it)) else null }
        val text = mapped ?: original

        val accent = pending
        if (accent != null) {
            pending = null
            if (text == null) {
                emit(accent.alone)
                return false
            }
            if (text == " ") {
                emit(accent.alone)
            } else if (text.length == 1 && text[0] in accent.vowels) {
                emit(Normalizer.normalize(text + accent.mark, Normalizer.Form.NFC))
            } else {
                emit(accent.alone)
                // A tecla segue normal (da para segurar, ex.: W para andar).
                if (mapped == null || mapped == original) return false
                emit(mapped)
            }
            return true
        }

        // Se o Android ja produz o caractere certo, nao mexe: a tecla pode ser segurada.
        if (mapped == null || mapped == original) return false
        emit(mapped)
        return true
    }

    private fun emit(text: String) {
        val ic = currentInputConnection ?: return
        if (inGame) {
            // Jogo sem campo de texto: tenta enviar como teclas (ex.: "/" no Minecraft)
            val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray())
            if (events != null) {
                val now = SystemClock.uptimeMillis()
                events.forEach {
                    ic.sendKeyEvent(
                        KeyEvent(
                            now, now, it.action, it.keyCode, 0, it.metaState,
                            KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                            KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
                        )
                    )
                }
                return
            }
        }
        ic.commitText(text, 1)
    }

    /** scanCodes do Linux para as posicoes do ABNT2 */
    private fun abnt2Char(scan: Int, shift: Boolean, caps: Boolean): String? {
        fun s(normal: String, shifted: String) = if (shift) shifted else normal
        return when (scan) {
            41 -> s("'", "\"")
            3 -> s("2", "@")
            7 -> "6"
            12 -> s("-", "_")
            13 -> s("=", "+")
            27 -> s("[", "{")
            39 -> if (shift != caps) "Ç" else "ç"
            43 -> s("]", "}")
            86 -> s("\\", "|")
            51 -> s(",", "<")
            52 -> s(".", ">")
            53 -> s(";", ":")
            89 -> s("/", "?")
            121 -> "."
            else -> null
        }
    }

    private fun altGrChar(scan: Int): String? = when (scan) {
        2 -> "¹"
        3 -> "²"
        4 -> "³"
        5 -> "£"
        6 -> "¢"
        7 -> "¬"
        13 -> "§"
        16 -> "/"
        17 -> "?"
        18 -> "€"
        27 -> "ª"
        43 -> "º"
        46 -> "₢"
        else -> null
    }
}
