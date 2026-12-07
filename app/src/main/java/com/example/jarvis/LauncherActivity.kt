package com.example.jarvis

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Public launcher entry point. MainActivity is protected by the shared
 * signature-level inter-assistant permission and is opened internally here.
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        })
        finish()
    }
}
