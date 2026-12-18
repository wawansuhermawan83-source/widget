package com.wawan.gametouchlock

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 40, 28, 28)
            setBackgroundColor(0xFF081426.toInt())
        }
        val title = TextView(this).apply {
            text = "GAME TOUCH LOCK"
            textSize = 25f
            setTextColor(0xFFEAF4FF.toInt())
        }
        val info = TextView(this).apply {
            text = "Blokir sentuhan di tepi atas ketika PUBG aktif.\n\nAktifkan layanan aksesibilitas agar aplikasi dapat menampilkan lapisan pelindung. Lapisan ini menahan sentuhan pada strip atas; bukan jaminan mematikan seluruh System UI."
            textSize = 15f
            setTextColor(0xFFB8C7DA.toInt())
            setPadding(0, 24, 0, 24)
        }
        val settings = Button(this).apply {
            text = "BUKA PENGATURAN AKSESIBILITAS"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val status = TextView(this).apply {
            text = "Paket PUBG yang dipantau: com.tencent.ig"
            setTextColor(0xFF8FBFFF.toInt())
            setPadding(0, 20, 0, 0)
        }
        root.addView(title)
        root.addView(info)
        root.addView(settings)
        root.addView(status)
        setContentView(root)
    }
}
