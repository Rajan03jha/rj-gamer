package com.rajan03jha.rjgamer

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/** ऐप icon को दबाकर रखने वाला shortcut: कैरेक्टर चालू / बंद */
class CharToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val service = Intent(this, CharService::class.java)
        when {
            CharService.running -> stopService(service)
            Settings.canDrawOverlays(this) -> startForegroundService(service.setAction(CharService.START))
            else -> startActivity(Intent(this, CharActivity::class.java))
        }
        finish()
    }
}
