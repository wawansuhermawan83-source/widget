package id.nickname.unicodekeyboard

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.inputmethod.InputConnection

class UnicodeImeService : InputMethodService() {
    private val target = "\uD81A\uDD10" // U+16910
    private val fullName = "GOD${target}HECATE"

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 8, 8, 8)
            setBackgroundColor(Color.rgb(27, 30, 39))
        }
        val heading = TextView(this).apply {
            text = "Unicode diagnostic keyboard"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 8)
        }
        root.addView(heading)

        fun addButton(label: String, action: () -> Unit) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 14f
                setOnClickListener { action() }
            }
            root.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }

        addButton("Uji simbol: ツ",) { commitDirect("\u30C4") }
        addButton("Uji simbol: 〆",) { commitDirect("\u〆") }
        addButton("Uji simbol: ★",) { commitDirect("\u2605") }
        addButton("Target 𖤐 — commit langsung",) { commitDirect(target) }
        addButton("Target 𖤐 — composing",) { commitComposing(target) }
        addButton("Target 𖤐 — per karakter",) { commitByCodePoint(target) }
        addButton("Nama lengkap — commit langsung",) { commitDirect(fullName) }
        addButton("Nama lengkap — composing",) { commitComposing(fullName) }
        addButton("Hapus satu karakter",) {
            val ic = currentInputConnection
            if (android.os.Build.VERSION.SDK_INT >= 24) {
                ic?.deleteSurroundingTextInCodePoints(1, 0)
            } else {
                ic?.deleteSurroundingText(2, 0)
            }
        }
        addButton("Sembunyikan keyboard") { requestHideSelf(0) }
        return root
    }

    private fun commitDirect(value: String) {
        currentInputConnection?.commitText(value, 1)
    }

    private fun commitComposing(value: String) {
        val ic: InputConnection = currentInputConnection ?: return
        ic.setComposingText(value, 1)
        ic.finishComposingText()
    }

    private fun commitByCodePoint(value: String) {
        val ic: InputConnection = currentInputConnection ?: return
        var offset = 0
        while (offset < value.length) {
            val codePoint = value.codePointAt(offset)
            val piece = String(Character.toChars(codePoint))
            ic.commitText(piece, 1)
            offset += Character.charCount(codePoint)
        }
    }
}
