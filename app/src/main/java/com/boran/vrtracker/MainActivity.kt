package com.boran.vrtracker

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import java.io.PrintWriter
import java.net.Socket
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var rotSensor: Sensor? = null
    private lateinit var statusView: TextView

    @Volatile private var running = true
    @Volatile private var latestAngles = floatArrayOf(0f, 0f, 0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        statusView = TextView(this).apply {
            setBackgroundColor(Color.BLACK)
            setTextColor(Color.GREEN)
            textSize = 18f
            gravity = Gravity.CENTER
            text = "VR Tracker Baslatiliyor..."
        }
        setContentView(statusView)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        startSenderThread()
    }

    override fun onResume() {
        super.onResume()
        rotSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
        SensorManager.getOrientation(rotMatrix, orientation)

        val yaw = Math.toDegrees(orientation[0].toDouble()).toFloat()
        val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        latestAngles = floatArrayOf(yaw, pitch, roll)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun startSenderThread() {
        thread(isDaemon = true) {
            while (running) {
                try {
                    Socket("127.0.0.1", 9002).use { socket ->
                        socket.tcpNoDelay = true
                        val out = PrintWriter(socket.getOutputStream(), true)
                        while (running && !socket.isClosed) {
                            val a = latestAngles
                            val line = String.format(Locale.US, "%.3f,%.3f,%.3f", a[0], a[1], a[2])
                            out.println(line)
                            if (out.checkError()) break
                            runOnUiThread {
                                statusView.setTextColor(Color.GREEN)
                                statusView.text = "BAGLI (127.0.0.1:9002)\n$line"
                            }
                            Thread.sleep(10)
                        }
                    }
                } catch (_: Exception) {
                    runOnUiThread {
                        statusView.setTextColor(Color.YELLOW)
                        statusView.text = "PC Bekleniyor (adb reverse tcp:9002)...\n" +
                            String.format(Locale.US, "%.1f, %.1f, %.1f", latestAngles[0], latestAngles[1], latestAngles[2])
                    }
                    Thread.sleep(1000)
                }
            }
        }
    }
}
