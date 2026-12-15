package id.wawan.virtualsensor

import android.app.Activity
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.PI

class MainActivity : Activity(), SensorEventListener {
    private lateinit var manager: SensorManager
    private var accel: Sensor? = null
    private var magnet: Sensor? = null
    private lateinit var status: TextView
    private lateinit var accelText: TextView
    private lateinit var magnetText: TextView
    private lateinit var anglesText: TextView
    private lateinit var ratesText: TextView
    private lateinit var toggle: Button

    private val gravity = FloatArray(3)
    private val magnetic = FloatArray(3)
    private val rotation = FloatArray(9)
    private val orientation = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false
    private var running = false
    private var previousAngles: FloatArray? = null
    private var previousTime = 0L
    private val filter = 0.18f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        manager = getSystemService(SENSOR_SERVICE) as SensorManager
        accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnet = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        makeUi()
        status.text = "Akselerometer: ${if (accel != null) "tersedia" else "tidak tersedia"}\n" +
            "Magnetometer: ${if (magnet != null) "tersedia" else "tidak tersedia"}"
    }

    private fun makeUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 28)
            setBackgroundColor(0xFF101820.toInt())
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)

        fun label(value: String, size: Float, bold: Boolean = false) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(0xFFF2F5F7.toInt())
                if (bold) setTypeface(typeface, Typeface.BOLD)
                setPadding(0, 10, 0, 10)
            }

        root.addView(label("VIRTUAL SENSOR LAB", 22f, true))
        root.addView(label(
            "Estimasi rotasi dari akselerometer + magnetometer. " +
                "Aplikasi ini tidak membuat sensor gyroscope Android baru.",
            14f
        ))
        status = label("Memeriksa sensor…", 15f, true)
        root.addView(status)
        toggle = Button(this).apply {
            text = "MULAI PEMANTAUAN"
            setOnClickListener { if (running) stopWatch() else startWatch() }
        }
        root.addView(toggle, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(label("DATA SENSOR", 17f, true))
        accelText = label("Akselerometer: —", 15f)
        magnetText = label("Magnetometer: —", 15f)
        root.addView(accelText)
        root.addView(magnetText)
        root.addView(label("ORIENTASI PERANGKAT", 17f, true))
        anglesText = label("Yaw: —    Pitch: —    Roll: —", 16f, true)
        root.addView(anglesText)
        root.addView(label("ESTIMASI LAJU ROTASI", 17f, true))
        ratesText = label("X: — °/s\nY: — °/s\nZ: — °/s", 22f, true)
        root.addView(ratesText)
        root.addView(label(
            "Nilai °/s dihitung dari perubahan sudut antar-sampel, bukan " +
                "pembacaan gyro fisik. Percepatan, getaran, dan gangguan magnet " +
                "dapat membuat estimasi tidak akurat.",
            13f
        ))
    }

    private fun startWatch() {
        if (accel == null || magnet == null) {
            status.text = "Sensor yang diperlukan tidak lengkap."
            return
        }
        hasGravity = false
        hasMagnetic = false
        previousAngles = null
        previousTime = 0L
        running = true
        manager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
        manager.registerListener(this, magnet, SensorManager.SENSOR_DELAY_GAME)
        toggle.text = "HENTIKAN PEMANTAUAN"
        status.text = "Pemantauan aktif — gerakkan ponsel perlahan."
    }

    private fun stopWatch() {
        manager.unregisterListener(this)
        running = false
        previousAngles = null
        toggle.text = "MULAI PEMANTAUAN"
        status.text = "Pemantauan dihentikan."
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running) return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            if (!hasGravity) {
                event.values.copyInto(gravity)
                hasGravity = true
            } else {
                for (i in 0..2) gravity[i] = filter * event.values[i] + (1f - filter) * gravity[i]
            }
            accelText.text = "Akselerometer: ${vec(event.values)} m/s²"
        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            if (!hasMagnetic) {
                event.values.copyInto(magnetic)
                hasMagnetic = true
            } else {
                for (i in 0..2) magnetic[i] = filter * event.values[i] + (1f - filter) * magnetic[i]
            }
            magnetText.text = "Magnetometer: ${vec(event.values)} µT"
        }
        if (!hasGravity || !hasMagnetic) return
        if (!SensorManager.getRotationMatrix(rotation, null, gravity, magnetic)) {
            status.text = "Orientasi belum stabil; ubah posisi ponsel."
            return
        }
        SensorManager.getOrientation(rotation, orientation)
        val now = event.timestamp
        val current = orientation.clone()
        val prior = previousAngles
        if (prior != null && previousTime > 0L && now > previousTime) {
            val dt = (now - previousTime) / 1_000_000_000f
            if (dt in 0.001f..0.25f) {
                val dps = FloatArray(3) { i ->
                    wrappedDelta(current[i], prior[i]) / dt * 180f / PI.toFloat()
                }
                ratesText.text = String.format(
                    Locale.US, "X: %7.1f °/s\nY: %7.1f °/s\nZ: %7.1f °/s",
                    dps[0], dps[1], dps[2]
                )
            }
        }
        previousAngles = current
        previousTime = now
        anglesText.text = String.format(
            Locale.US, "Yaw: %.1f°    Pitch: %.1f°    Roll: %.1f°",
            Math.toDegrees(orientation[0].toDouble()),
            Math.toDegrees(orientation[1].toDouble()),
            Math.toDegrees(orientation[2].toDouble())
        )
    }

    private fun wrappedDelta(now: Float, before: Float): Float {
        var d = now - before
        while (d > PI) d -= (2.0 * PI).toFloat()
        while (d < -PI) d += (2.0 * PI).toFloat()
        return d
    }

    private fun vec(v: FloatArray) =
        String.format(Locale.US, "%.2f, %.2f, %.2f", v[0], v[1], v[2])

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onPause() {
        super.onPause()
        if (running) stopWatch()
    }

    override fun onDestroy() {
        manager.unregisterListener(this)
        super.onDestroy()
    }
}
