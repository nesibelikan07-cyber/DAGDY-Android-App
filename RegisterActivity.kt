package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.util.Patterns
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class RegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val name = findViewById<TextInputEditText>(R.id.etRegisterName)
        val email = findViewById<TextInputEditText>(R.id.etRegisterEmail)
        val password = findViewById<TextInputEditText>(R.id.etRegisterPassword)
        val confirm = findViewById<TextInputEditText>(R.id.etRegisterConfirmPassword)
        val register = findViewById<MaterialButton>(R.id.btnRegister)

        findViewById<TextView>(R.id.tvGoLogin).setOnClickListener {
            finish()
        }

        register.setOnClickListener {

            val fullName = name.text.toString().trim()
            val userEmail = email.text.toString().trim()
            val userPassword = password.text.toString()
            val confirmPassword = confirm.text.toString()

            when {
                fullName.isEmpty() -> name.error = "Атыңызды енгізіңіз"

                userEmail.isEmpty() ||
                        !Patterns.EMAIL_ADDRESS.matcher(userEmail).matches() ->
                    email.error = "Email дұрыс емес"

                userPassword.length < 6 ->
                    password.error = "Кемінде 6 таңба енгізіңіз"

                userPassword != confirmPassword ->
                    confirm.error = "Құпиясөздер сәйкес емес"

                else -> createAccount(
                    fullName,
                    userEmail,
                    userPassword,
                    register
                )
            }
        }
    }

    private fun createAccount(
        name: String,
        email: String,
        password: String,
        button: MaterialButton
    ) {
        button.isEnabled = false
        button.text = "Тіркелуде..."

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->

                if (task.isSuccessful) {

                    val uid = auth.currentUser?.uid

                    if (uid == null) {
                        showError(button, "Пайдаланушы табылмады")
                        return@addOnCompleteListener
                    }

                    saveUserProfile(uid, name, email, button)

                } else {
                    Log.e("DAGDY", "Registration error", task.exception)

                    showError(
                        button,
                        task.exception?.localizedMessage
                            ?: "Тіркелу қатесі"
                    )
                }
            }
    }

    private fun saveUserProfile(
        uid: String,
        name: String,
        email: String,
        button: MaterialButton
    ) {
        button.text = "Профиль сақталуда..."

        val user = hashMapOf(
            "uid" to uid,
            "fullName" to name,
            "email" to email,
            "skillsToTeach" to emptyList<String>(),
            "skillsToLearn" to emptyList<String>(),
            "skillPoints" to 0,
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("users")
            .document(uid)
            .set(user)
            .addOnSuccessListener {

                Toast.makeText(
                    this,
                    "DAGDY-ға сәтті тіркелдіңіз!",
                    Toast.LENGTH_SHORT
                ).show()

                openHome()
            }
            .addOnFailureListener { error ->

                Log.e("DAGDY", "Firestore error", error)

                button.isEnabled = true
                button.text = "Қайта сақтау"

                Toast.makeText(
                    this,
                    "Профильді сақтау қатесі: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun openHome() {
        val intent = Intent(this, HomeActivity::class.java)

        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    private fun showError(
        button: MaterialButton,
        message: String
    ) {
        button.isEnabled = true
        button.text = "Аккаунт құру"

        Toast.makeText(
            this,
            message,
            Toast.LENGTH_LONG
        ).show()
    }
}