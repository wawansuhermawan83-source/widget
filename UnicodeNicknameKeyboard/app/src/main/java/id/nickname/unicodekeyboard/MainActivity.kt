package id.nickname.unicodekeyboard

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(17, 20, 28))
        }
        fun text(value: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                setPadding(0, 10, 0, 10)
            }
        fun button(label: String, action: () -> Unit) =
            Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { action() }
            }
        layout.addView(text("Unicode Nickname Keyboard", 23f))
        layout.addView(text(
            "Keyboard uji untuk memasukkan karakter melalui Android InputConnection. " +
            "Tidak mengubah PUBG dan tidak melewati validasi server.", 15f,
            Color.LTGRAY
        ))
        layout.addView(button("1. Aktifkan keyboard") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        layout.addView(button("2. Pilih Unicode Nickname Keyboard") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .showInputMethodPicker()
        })
        layout.addView(text(
            "Setelah dipilih, buka kolom teks biasa untuk menguji. " +
            "Di PUBG, hasil bergantung pada dukungan kolom nickname dan validasi game.",
            14f, Color.LTGRAY
        ))
        layout.addView(text("Karakter target: 𖤐  (U+16910)", 20f))
        layout.addView(text("Nama target: GOD𖤐HECATE", 20f))
        setContentView(layout)
    }
}
