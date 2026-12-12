package com.motionlab.sensormotionlab

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private lateinit var status: TextView
    private lateinit var rollValue: TextView
    private lateinit var pitchValue: TextView
    private lateinit var headingValue: TextView
    private lateinit var accelValue: TextView
    private lateinit var magnetValue: TextView
    private lateinit var sensitivityValue: TextView
    private var gravityVector = FloatArray(3)
    private var magnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false
    private var angles = FloatArray(3)
    private var offset = FloatArray(3)
    private var sensitivity = 0.90f
    private var lastTimestamp = 0L
    private var deltaTime = 0.016f
    private var calibrated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        buildUi()
        refreshStatus()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(22))
            setBackgroundColor(Color.rgb(7, 13, 25))
        }
        val scroll = android.widget.ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(text("SENSOR MOTION LAB", 12, BLUE, true))
        content.addView(text("Motion diagnostics", 28, Color.WHITE, true))
        content.addView(text("Live device orientation · local sensor processing", 13, MUTED, false))
        status = text("Checking sensors…", 14, Color.WHITE, true)
        panel(content).addView(status)

        val orientationPanel = panel(content)
        orientationPanel.addView(text("ESTIMATED ORIENTATION", 11, BLUE_SOFT, true))
        rollValue = metric(orientationPanel, "ROLL · X", "0.0°")
        pitchValue = metric(orientationPanel, "PITCH · Y", "0.0°")
        headingValue = metric(orientationPanel, "HEADING · Z", "0.0°")
        orientationPanel.addView(text("Calculated from accelerometer and magnetometer. Heading can be affected by magnetic interference.", 11, MUTED, false))

        val sensors = panel(content)
        sensors.addView(text("SENSOR AVAILABILITY", 11, BLUE_SOFT, true))
        accelValue = metric(sensors, "Accelerometer", "Checking")
        magnetValue = metric(sensors, "Magnetometer", "Checking")

        val tuning = panel(content)
        tuning.addView(text("RESPONSE TUNING", 11, BLUE_SOFT, true))
        sensitivityValue = text("Sensitivity · 0.90×", 15, Color.WHITE, true)
        tuning.addView(sensitivityValue)
        tuning.addView(SeekBar(this).apply {
            max = 175
            progress = 65
            progressTintList = android.content.res.ColorStateList.valueOf(BLUE)
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.rgb(135, 195, 255))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    sensitivity = 0.25f + value / 100f
                    sensitivityValue.text = String.format(Locale.US, "Sensitivity · %.2f×", sensitivity)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setGravity(Gravity.CENTER)
        }
        actions.addView(Button(this).apply {
            text = "Calibrate"
            setOnClickListener {
                offset = angles.copyOf()
                calibrated = true
                status.text = "Calibrated · neutral position saved for this session"
            }
        }, LinearLayout.LayoutParams(0, dp(50), 1f))
        actions.addView(Button(this).apply {
            text = "Reset"
            setOnClickListener {
                offset = FloatArray(3)
                calibrated = false
                status.text = "Calibration reset"
            }
        }, LinearLayout.LayoutParams(0, dp(50), 1f))
        tuning.addView(actions)

        content.addView(text("ABOUT THE MOTION FILTER", 11, BLUE_SOFT, true).apply {
            setPadding(0, dp(18), 0, dp(5))
        })
        content.addView(text(
            "The default 0.90× setting and time-based low-pass filter aim for a calm, steady visual response reminiscent of iPhone motion interfaces. It is a tuning preference, not an iPhone sensor profile. This app cannot create a physical gyroscope, expose a system-wide virtual sensor, or make PUBG Mobile detect gyro input.",
            12, MUTED, false
        ))
        setContentView(root)
    }

    private fun panel(parent: LinearLayout): LinearLayout {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(17, 29, 48))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.rgb(35, 53, 78))
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return view
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun metric(parent: LinearLayout, name: String, initial: String): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(text(name, 13, MUTED, false), LinearLayout.LayoutParams(0, dp(44), 1f))
        val value = text(initial, 18, Color.WHITE, true).apply { gravity = Gravity.END }
        row.addView(value)
        parent.addView(row)
        return value
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnetometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        lastTimestamp = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        val dt = if (lastTimestamp == 0L) 0.016f
            else ((event.timestamp - lastTimestamp) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
        lastTimestamp = event.timestamp
        deltaTime = dt
        val inputAlpha = (dt / (0.12f + dt)).coerceIn(0.04f, 0.55f)

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasGravity) event.values.copyInto(gravityVector)
                else for (i in 0..2) gravityVector[i] += inputAlpha * (event.values[i] - gravityVector[i])
                hasGravity = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (!hasMagnetic) event.values.copyInto(magnetic)
                else for (i in 0..2) magnetic[i] += inputAlpha * (event.values[i] - magnetic[i])
                hasMagnetic = true
            }
        }
        if (hasGravity && hasMagnetic) updateOrientation()
    }

    private fun updateOrientation() {
        val rotation = FloatArray(9)
        val inclination = FloatArray(9)
        if (!SensorManager.getRotationMatrix(rotation, inclination, gravityVector, magnetic)) return
        val orientation = FloatArray(3)
        SensorManager.getOrientation(rotation, orientation)
        val raw = floatArrayOf(
            Math.toDegrees(orientation[2].toDouble()).toFloat(),
            Math.toDegrees(orientation[1].toDouble()).toFloat(),
            Math.toDegrees(orientation[0].toDouble()).toFloat()
        )
        val response = (deltaTime / (0.085f + deltaTime)).coerceIn(0.06f, 0.45f)
        for (i in 0..2) {
            var difference = raw[i] - angles[i]
            while (difference > 180f) difference -= 360f
            while (difference < -180f) difference += 360f
            angles[i] += difference * response
        }
        fun displayed(index: Int): Float {
            var value = (angles[index] - offset[index]) * sensitivity
            while (value > 180f) value -= 360f
            while (value < -180f) value += 360f
            return value
        }
        runOnUiThread {
            rollValue.text = String.format(Locale.US, "%.1f°", displayed(0))
            pitchValue.text = String.format(Locale.US, "%.1f°", displayed(1))
            headingValue.text = String.format(Locale.US, "%.1f°", displayed(2))
            if (status.text.toString().startsWith("Checking")) {
                status.text = if (calibrated) "Sensors active · calibrated" else "Sensors active · ready"
            }
        }
    }

    private fun refreshStatus() {
        accelValue.text = if (accelerometer != null) "Available" else "Not detected"
        magnetValue.text = if (magnetometer != null) "Available" else "Not detected"
        status.text = when {
            accelerometer == null && magnetometer == null -> "No supported motion sensors detected"
            accelerometer == null -> "Accelerometer unavailable"
            magnetometer == null -> "Magnetometer unavailable"
            else -> "Sensors detected · waiting for live readings"
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private val BLUE = Color.rgb(70, 158, 255)
        private val BLUE_SOFT = Color.rgb(145, 190, 235)
        private val MUTED = Color.rgb(174, 190, 210)
    }
}
