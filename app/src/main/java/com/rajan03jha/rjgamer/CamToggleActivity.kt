package com.rajan03jha.rjgamer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle

/** मेन्यू से तैरता कैमरा: Android कैमरा सिर्फ़ सामने वाली स्क्रीन से चालू होने देता है */
class CamToggleActivity : Activity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setVisible(true)
    }

    override fun onResume() {
        super.onResume()
        if (done) return
        done = true
        val service = Intent(this, CamOnlyService::class.java)
        when {
            CamOnlyService.running -> stopService(service)
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED ->
                startForegroundService(service)
            else -> startActivity(Intent(this, MainActivity::class.java))
        }
        window.decorView.postDelayed({ finish() }, 300)
    }
}
