package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()

        val email = findViewById<TextInputEditText>(R.id.etLoginEmail)
        val password = findViewById<TextInputEditText>(R.id.etLoginPassword)
        val login = findViewById<MaterialButton>(R.id.btnLogin)

        findViewById<TextView>(R.id.tvGoRegister).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        findViewById<TextView>(R.id.tvForgotPassword).setOnClickListener {
            val userEmail = email.text.toString().trim()

            if (!Patterns.EMAIL_ADDRESS.matcher(userEmail).matches()) {
                email.error = "Алдымен дұрыс Email енгізіңіз"
                return@setOnClickListener
            }

            auth.sendPasswordResetEmail(userEmail)
                .addOnSuccessListener {
                    Toast.makeText(
                        this,
                        "Қалпына келтіру хаты жіберілді",
                        Toast.LENGTH_LONG
                    ).show()
                }
                .addOnFailureListener { error ->
                    Toast.makeText(
                        this,
                        error.localizedMessage ?: "Қате орын алды",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }

        login.setOnClickListener {
            val userEmail = email.text.toString().trim()
            val userPassword = password.text.toString()

            when {
                userEmail.isEmpty() ||
                        !Patterns.EMAIL_ADDRESS.matcher(userEmail).matches() -> {
                    email.error = "Email дұрыс емес"
                }

                userPassword.isEmpty() -> {
                    password.error = "Құпиясөзді енгізіңіз"
                }

                else -> signIn(userEmail, userPassword, login)
            }
        }
    }

    private fun signIn(
        email: String,
        password: String,
        button: MaterialButton
    ) {
        button.isEnabled = false
        button.text = "Кіру..."

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->

                if (task.isSuccessful) {

                    Toast.makeText(
                        this,
                        "Қош келдіңіз!",
                        Toast.LENGTH_SHORT
                    ).show()

                    val intent = Intent(this, HomeActivity::class.java)
                    intent.flags =
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK

                    startActivity(intent)
                    finish()

                } else {

                    button.isEnabled = true
                    button.text = "Жүйеге кіру"

                    Toast.makeText(
                        this,
                        task.exception?.localizedMessage
                            ?: "Кіру қатесі",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }
}