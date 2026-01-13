package com.sentinel.shake

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var fusedLocation: FusedLocationProviderClient
    private var lastShakeTime = 0L

    companion object {
        private const val PERMISSION_REQUEST_CODE = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val phoneInput = findViewById<EditText>(R.id.phoneInput)
        val saveBtn = findViewById<Button>(R.id.saveBtn)

        val prefs = getSharedPreferences("SENTINEL", MODE_PRIVATE)
        phoneInput.setText(prefs.getString("number", ""))

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        fusedLocation = LocationServices.getFusedLocationProviderClient(this)

        requestNecessaryPermissions()

        saveBtn.setOnClickListener {
            val numberText = phoneInput.text.toString()
            if (numberText.isEmpty()) {
                Toast.makeText(this, "Enter a number first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit().putString("number", numberText).apply()
            Toast.makeText(this, "Number Saved. Shake your phone to send WhatsApp!", Toast.LENGTH_SHORT).show()

            // Register sensor immediately so shake works after saving
            sensorManager.registerListener(
                this,
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    private fun requestNecessaryPermissions() {
        val permissionsNeeded = mutableListOf<String>()
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            permissionsNeeded.add(android.Manifest.permission.ACCESS_FINE_LOCATION)

        if (permissionsNeeded.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsNeeded.toTypedArray(), PERMISSION_REQUEST_CODE)
        }
    }

    override fun onResume() {
        super.onResume()
        sensorManager.registerListener(
            this,
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
            SensorManager.SENSOR_DELAY_NORMAL
        )
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val magnitude = Math.sqrt((x * x + y * y + z * z).toDouble())
        val now = System.currentTimeMillis()

        if (magnitude > 15 && now - lastShakeTime > 3000) {
            lastShakeTime = now
            Toast.makeText(this, "Shake detected! Preparing WhatsApp message...", Toast.LENGTH_SHORT).show()
            sendEmergencyWhatsApp()
        }
    }

    private fun sendEmergencyWhatsApp() {
        val number = getSharedPreferences("SENTINEL", MODE_PRIVATE)
            .getString("number", null) ?: return

        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestNecessaryPermissions()
            return
        }

        // High-accuracy location request
        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 1000
        ).setMaxUpdates(1).build()

        fusedLocation.requestLocationUpdates(
            locationRequest,
            object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val location: Location? = result.lastLocation
                    if (location != null) {
                        val message =
                            "🚨 EMERGENCY! I'm in Danger, sending you my current location: https://maps.google.com/?q=${location.latitude},${location.longitude}"
                        try {
                            // Open WhatsApp with pre-filled message
                            val url = "https://api.whatsapp.com/send?phone=$number&text=${Uri.encode(message)}"
                            val intent = Intent(Intent.ACTION_VIEW)
                            intent.setPackage("com.whatsapp")
                            intent.data = Uri.parse(url)
                            startActivity(intent)
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(
                                this@MainActivity,
                                "WhatsApp not installed!",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            "Unable to fetch location!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    fusedLocation.removeLocationUpdates(this)
                }
            },
            mainLooper
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
