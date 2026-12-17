package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class SkillsActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth

    private lateinit var teachInput: TextInputEditText
    private lateinit var learnInput: TextInputEditText
    private lateinit var teachList: TextView
    private lateinit var learnList: TextView

    private val teachSkills = mutableListOf<String>()
    private val learnSkills = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_skills)

        onBackPressedDispatcher.addCallback(this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goToHome()
                }
            }
        )

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        teachInput = findViewById(R.id.etTeachSkill)
        learnInput = findViewById(R.id.etLearnSkill)
        teachList = findViewById(R.id.tvTeachList)
        learnList = findViewById(R.id.tvLearnList)

        setupBottomNavigation()

        findViewById<MaterialButton>(R.id.btnAddTeach)
            .setOnClickListener {
                addSkill(
                    teachInput,
                    "skillsToTeach",
                    teachSkills,
                    teachList
                )
            }

        findViewById<MaterialButton>(R.id.btnAddLearn)
            .setOnClickListener {
                addSkill(
                    learnInput,
                    "skillsToLearn",
                    learnSkills,
                    learnList
                )
            }

        loadSkills()
    }

    private fun goToHome() {
        val intent = Intent(this, HomeActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(intent)
        finish()
    }

    // Төменгі навигация
    private fun setupBottomNavigation() {

        val navigation =
            findViewById<BottomNavigationView>(R.id.bottomNavigation)

        navigation.selectedItemId = R.id.navSkills

        navigation.setOnItemSelectedListener { item ->

            when (item.itemId) {

                R.id.navHome -> {
                    startActivity(
                        Intent(this, HomeActivity::class.java)
                    )
                    finish()
                    true
                }

                R.id.navSkills -> true

                R.id.navChats -> {
                    startActivity(
                        Intent(this, ChatsActivity::class.java)
                    )
                    finish()
                    true
                }

                R.id.navProfile -> {
                    startActivity(
                        Intent(this, ProfileActivity::class.java)
                    )
                    finish()
                    true
                }

                else -> false
            }
        }
    }

    // Дағды қосу
    private fun addSkill(
        input: TextInputEditText,
        field: String,
        list: MutableList<String>,
        display: TextView
    ) {

        val skill = input.text.toString().trim()

        if (skill.isEmpty()) {
            input.error = "Дағды атауын енгізіңіз"
            return
        }

        if (list.any { it.equals(skill, ignoreCase = true) }) {
            input.error = "Бұл дағды бұрын қосылған"
            return
        }

        val user = auth.currentUser ?: return
        val uid = user.uid

        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicUsers").document(uid)

        userRef.update(field, FieldValue.arrayUnion(skill))
            .addOnSuccessListener {

                userRef.get().addOnSuccessListener { document ->

                    val publicData = hashMapOf(
                        "uid" to uid,
                        "fullName" to (
                                document.getString("fullName")
                                    ?: "DAGDY пайдаланушысы"
                                ),
                        "skillsToTeach" to (
                                document.get("skillsToTeach")
                                        as? List<String>
                                    ?: emptyList<String>()
                                ),
                        "skillsToLearn" to (
                                document.get("skillsToLearn")
                                        as? List<String>
                                    ?: emptyList<String>()
                                )
                    )

                    publicRef.set(publicData)
                        .addOnSuccessListener {

                            list.add(skill)
                            updateList(list, display)
                            input.text?.clear()

                            Toast.makeText(
                                this,
                                "Дағды сәтті қосылды!",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .addOnFailureListener {

                            Toast.makeText(
                                this,
                                "Ашық профильді сақтау мүмкін болмады",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
            .addOnFailureListener {

                Toast.makeText(
                    this,
                    "Сақтау кезінде қате пайда болды",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Дағдыларды жүктеу
    private fun loadSkills() {

        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {

                    teachSkills.clear()
                    learnSkills.clear()

                    teachSkills.addAll(
                        document.get("skillsToTeach")
                                as? List<String>
                            ?: emptyList()
                    )

                    learnSkills.addAll(
                        document.get("skillsToLearn")
                                as? List<String>
                            ?: emptyList()
                    )

                    updateList(teachSkills, teachList)
                    updateList(learnSkills, learnList)
                }
            }
            .addOnFailureListener {

                Toast.makeText(
                    this,
                    "Дағдыларды жүктеу мүмкін болмады",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    // Тізімді экранға шығару
    private fun updateList(
        list: List<String>,
        display: TextView
    ) {

        display.text = if (list.isEmpty()) {

            "Әзірге дағды қосылмаған"

        } else {

            list.mapIndexed { index, skill ->
                "${index + 1}. $skill"
            }.joinToString("\n")
        }
    }
}