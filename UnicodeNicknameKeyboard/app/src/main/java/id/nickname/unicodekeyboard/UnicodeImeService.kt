package id.nickname.unicodekeyboard

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class UnicodeImeService : InputMethodService() {
    private val target = "\uD81A\uDD10" // U+16910
    private val fullName = "GOD${target}HECATE"

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(24, 27, 35))
            isVerticalScrollBarEnabled = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(10))
            setBackgroundColor(Color.rgb(24, 27, 35))
        }
        scroll.addView(root)

        val heading = TextView(this).apply {
            text = "UNICODE TEST KEYBOARD"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), dp(8))
        }
        root.addView(heading, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val note = TextView(this).apply {
            text = "Uji setiap metode satu per satu pada kolom nickname."
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(4), dp(6))
        }
        root.addView(note)

        fun addButton(label: String, action: () -> Unit) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 13f
                minHeight = dp(42)
                minimumHeight = dp(42)
                minWidth = 0
                setPadding(dp(8), dp(3), dp(8), dp(3))
                setOnClickListener { action() }
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
            )
            params.bottomMargin = dp(4)
            root.addView(button, params)
        }

        addButton("Uji kontrol  |  ツ") { commitDirect("\u30C4") }
        addButton("Uji simbol  |  〆") { commitDirect("〆") }
        addButton("Uji simbol  |  ★") { commitDirect("\u2605") }
        addButton("Target 𖤐  |  commit langsung") { commitDirect(target) }
        addButton("Target 𖤐  |  composing") { commitComposing(target) }
        addButton("Target 𖤐  |  per karakter") { commitByCodePoint(target) }
        addButton("Nama lengkap  |  commit langsung") { commitDirect(fullName) }
        addButton("Nama lengkap  |  composing") { commitComposing(fullName) }
        addButton("Hapus satu karakter") {
            val ic = currentInputConnection
            if (android.os.Build.VERSION.SDK_INT >= 24) {
                ic?.deleteSurroundingTextInCodePoints(1, 0)
            } else {
                ic?.deleteSurroundingText(2, 0)
            }
        }
        addButton("Sembunyikan keyboard") { requestHideSelf(0) }
        return scroll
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
            ic.commitText(String(Character.toChars(codePoint)), 1)
            offset += Character.charCount(codePoint)
        }
    }
}
