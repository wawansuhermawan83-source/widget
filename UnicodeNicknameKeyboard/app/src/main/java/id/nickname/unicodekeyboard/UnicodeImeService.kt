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
    private val star = "\uD81A\uDD10" // U+16910, BAMUM LETTER PHASE-D NGKEURI
    private val control = "\u30C4"   // ツ, control character previously observed to work
    private val fullName = "GOD${star}HECATE"

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 8, 8, 8)
            setBackgroundColor(Color.rgb(27, 30, 39))
        }
        val heading = TextView(this).apply {
            text = "Unicode test keyboard"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 8)
        }
        root.addView(heading)

        fun addButton(label: String, value: String) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 16f
                setOnClickListener { commit(value) }
            }
            root.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        addButton("Uji kontrol: ツ", control)
        addButton("Uji target: 𖤐 (U+16910)", star)
        addButton("Masukkan nama: GOD𖤐HECATE", fullName)
        addButton("Hapus satu karakter", "")
        (root.getChildAt(root.childCount - 1) as Button).setOnClickListener {
            if (android.os.Build.VERSION.SDK_INT >= 24) {
                currentInputConnection?.deleteSurroundingTextInCodePoints(1, 0)
            } else {
                currentInputConnection?.deleteSurroundingText(2, 0)
            }
        }
        val hide = Button(this).apply {
            text = "Sembunyikan keyboard"
            isAllCaps = false
            setOnClickListener { requestHideSelf(0) }
        }
        root.addView(hide)
        return root
    }

    private fun commit(value: String) {
        val ic: InputConnection = currentInputConnection ?: return
        ic.commitText(value, 1)
    }
}
