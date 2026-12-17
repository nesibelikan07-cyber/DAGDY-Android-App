package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Firebase іске қосу
        FirebaseApp.initializeApp(this)

        auth = FirebaseAuth.getInstance()

        // Егер аккаунтқа бұрын кірген болса,
        // бірден басты бетке өтеді
        if (auth.currentUser != null) {
            openHome()
            return
        }

        // Аккаунтқа кірмеген жағдайда бастапқы экран
        setContentView(R.layout.activity_main)

        checkFirebaseStatus()

        findViewById<MaterialButton>(R.id.btnStart)
            .setOnClickListener {
                startActivity(
                    Intent(this, LoginActivity::class.java)
                )
            }
    }

    private fun checkFirebaseStatus() {

        val status = findViewById<TextView>(
            R.id.tvFirebaseStatus
        )

        if (FirebaseApp.getApps(this).isNotEmpty()) {
            status.text = "● Firebase жүйесі қосылған"
            status.setTextColor(
                getColor(R.color.dagdy_green)
            )
        } else {
            status.text = "Firebase қосылмаған"
        }
    }

    private fun openHome() {

        val intent = Intent(
            this,
            HomeActivity::class.java
        )

        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }
}