package com.example.nursync

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show splash layout (optional)
        setContentView(R.layout.activity_splash)

        // Launch login after delay
        GlobalScope.launch(Dispatchers.Main) {
            delay(1500) // 1.5 seconds
            startActivity(Intent(this@SplashActivity, sn_login::class.java))
            finish() // close splash so it can't be returned to
        }
    }
}
