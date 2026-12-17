package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AchievementsActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var tvPoints: TextView
    private lateinit var tvCompleted: TextView
    private lateinit var tvLevel: TextView
    private lateinit var achievementContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_achievements)

        tvPoints = findViewById(R.id.tvAchievementPoints)
        tvCompleted = findViewById(R.id.tvCompletedExchanges)
        tvLevel = findViewById(R.id.tvAchievementLevel)
        achievementContainer = findViewById(R.id.achievementContainer)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener {
            finish()
        }

        setupBottomNavigation()
        loadUserPoints()
        loadCompletedExchanges()
    }

    private fun loadUserPoints() {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                val points = document.getLong("skillPoints") ?: 0L

                tvPoints.text = points.toString()
                updateLevel(points)
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Ұпайларды жүктеу мүмкін болмады",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun updateLevel(points: Long) {
        val level = when {
            points >= 300 -> 4
            points >= 150 -> 3
            points >= 50 -> 2
            else -> 1
        }

        tvLevel.text = level.toString()
    }

    private fun loadCompletedExchanges() {
        val uid = auth.currentUser?.uid ?: return

        var senderLoaded = false
        var receiverLoaded = false

        val completedIds = mutableSetOf<String>()

        fun updateResult() {
            if (senderLoaded && receiverLoaded) {
                val count = completedIds.size
                tvCompleted.text = count.toString()
                showAchievements(count)
            }
        }

        db.collection("requests")
            .whereEqualTo("fromUid", uid)
            .whereEqualTo("status", "completed")
            .get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.forEach {
                    completedIds.add(it.id)
                }
                senderLoaded = true
                updateResult()
            }
            .addOnFailureListener {
                senderLoaded = true
                receiverLoaded = true
                showLoadError()
            }

        db.collection("requests")
            .whereEqualTo("toUid", uid)
            .whereEqualTo("status", "completed")
            .get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.forEach {
                    completedIds.add(it.id)
                }
                receiverLoaded = true
                updateResult()
            }
            .addOnFailureListener {
                senderLoaded = true
                receiverLoaded = true
                showLoadError()
            }
    }

    private fun showLoadError() {
        Toast.makeText(
            this,
            "Алмасуларды жүктеу кезінде қате пайда болды",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun showAchievements(count: Int) {
        achievementContainer.removeAllViews()

        addAchievement(
            "🌱",
            "Алғашқы қадам",
            "Бірінші алмасуды аяқта",
            count >= 1
        )

        addAchievement(
            "⭐",
            "Белсенді үйренуші",
            "5 алмасуды аяқта",
            count >= 5
        )

        addAchievement(
            "🏆",
            "Шебер тәлімгер",
            "10 алмасуды аяқта",
            count >= 10
        )
    }

    private fun addAchievement(
        emoji: String,
        title: String,
        description: String,
        unlocked: Boolean
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 18, 18, 18)
            setBackgroundResource(R.drawable.dagdy_card_bg)
            alpha = if (unlocked) 1f else 0.55f
        }

        val icon = TextView(this).apply {
            text = emoji
            textSize = 28f
        }

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 0, 0, 0)
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(android.graphics.Color.rgb(32, 35, 58))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }

        val descriptionView = TextView(this).apply {
            text = description
            textSize = 13f
            setTextColor(android.graphics.Color.rgb(133, 133, 154))
            setPadding(0, 5, 0, 0)
        }

        val statusView = TextView(this).apply {
            text = if (unlocked) "Алынды ✓" else "Құлыптаулы"
            textSize = 11f
            setTextColor(
                if (unlocked) android.graphics.Color.rgb(32, 167, 121)
                else android.graphics.Color.rgb(133, 133, 154)
            )
            setPadding(0, 5, 0, 0)
        }

        textColumn.addView(titleView)
        textColumn.addView(descriptionView)
        textColumn.addView(statusView)

        card.addView(icon)
        card.addView(textColumn)

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(12)
        }

        achievementContainer.addView(card, params)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun setupBottomNavigation() {
        val bottomNavigation =
            findViewById<BottomNavigationView>(R.id.bottomNavigation)

        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.navHome -> {
                    startActivity(Intent(this, HomeActivity::class.java))
                    finish()
                    true
                }

                R.id.navSkills -> {
                    startActivity(Intent(this, SkillsActivity::class.java))
                    finish()
                    true
                }

                R.id.navChats -> {
                    startActivity(Intent(this, ChatsActivity::class.java))
                    finish()
                    true
                }

                R.id.navProfile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    finish()
                    true
                }

                else -> false
            }
        }
    }
}