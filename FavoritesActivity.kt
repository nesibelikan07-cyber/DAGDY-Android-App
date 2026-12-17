package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class FavoritesActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        container = findViewById(R.id.favoritesContainer)

        findViewById<MaterialToolbar>(R.id.toolbar)
            .setNavigationOnClickListener {
                goHome()
            }

        setupSystemBack()
        loadFavorites()
    }

    private fun goHome() {
        val intent = Intent(this, HomeActivity::class.java)

        intent.flags =
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP

        startActivity(intent)
        finish()
    }

    private fun setupSystemBack() {
        onBackPressedDispatcher.addCallback(
            this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goHome()
                }
            }
        )
    }

    override fun onResume() {
        super.onResume()
        if (::container.isInitialized) loadFavorites()
    }

    private fun loadFavorites() {

        val uid = auth.currentUser?.uid ?: return

        container.removeAllViews()

        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { userDoc ->

                val favoriteIds =
                    (userDoc.get("favoriteUsers") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()

                if (favoriteIds.isEmpty()) {
                    showEmpty()
                    return@addOnSuccessListener
                }

                var loaded = 0
                var failed = 0

                favoriteIds.forEach { favoriteUid ->

                    db.collection("publicUsers")
                        .document(favoriteUid)
                        .get()
                        .addOnSuccessListener { document ->

                            loaded++

                            if (document.exists()) {
                                addFavoriteCard(
                                    favoriteUid,
                                    document.getString("fullName")
                                        ?: "DAGDY пайдаланушысы",
                                    document.getString("photoBase64"),
                                    (document.get("skillsToTeach") as? List<*>)
                                        ?.filterIsInstance<String>()
                                        ?: emptyList()
                                )
                            }

                            if (loaded + failed == favoriteIds.size &&
                                container.childCount == 0
                            ) {
                                showEmpty()
                            }
                        }
                        .addOnFailureListener {
                            failed++
                            if (loaded + failed == favoriteIds.size &&
                                container.childCount == 0
                            ) {
                                showEmpty()
                            }
                        }
                }
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Таңдаулыларды жүктеу қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun addFavoriteCard(
        partnerUid: String,
        name: String,
        photo: String?,
        skills: List<String>
    ) {

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundResource(R.drawable.dagdy_card_bg)
            elevation = dp(3).toFloat()
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
            setImageResource(R.drawable.ic_person)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }

        if (!photo.isNullOrEmpty()) {
            try {
                val bytes = android.util.Base64.decode(
                    photo,
                    android.util.Base64.DEFAULT
                )
                Glide.with(this)
                    .load(bytes)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .into(avatar)
            } catch (_: Exception) {
                avatar.setImageResource(R.drawable.ic_person)
            }
        }

        val nameView = TextView(this).apply {
            text = name
            textSize = 17f
            setTextColor(getColor(R.color.dagdy_navy))
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(14), 0, 0, 0)
        }

        row.addView(avatar)
        row.addView(nameView)

        val skillsView = TextView(this).apply {
            text = if (skills.isEmpty()) {
                "Үйрететін дағдылары көрсетілмеген"
            } else {
                "🎯 Үйрете алады:\n${skills.joinToString(", ")}"
            }
            textSize = 14f
            setTextColor(getColor(R.color.dagdy_text))
            setPadding(0, dp(16), 0, dp(12))
        }

        val removeButton = MaterialButton(this).apply {
            text = "★ Таңдаулылардан алып тастау"
            isAllCaps = false

            setOnClickListener {
                isEnabled = false

                val uid = auth.currentUser?.uid ?: return@setOnClickListener

                db.collection("users")
                    .document(uid)
                    .update(
                        "favoriteUsers",
                        FieldValue.arrayRemove(partnerUid)
                    )
                    .addOnSuccessListener {
                        Toast.makeText(
                            this@FavoritesActivity,
                            "Таңдаулылардан алынды",
                            Toast.LENGTH_SHORT
                        ).show()
                        loadFavorites()
                    }
                    .addOnFailureListener { error ->
                        isEnabled = true
                        Toast.makeText(
                            this@FavoritesActivity,
                            "Өшіру қатесі: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }

        card.addView(row)
        card.addView(skillsView)
        card.addView(removeButton)

        container.addView(
            card,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        )
    }

    private fun showEmpty() {
        container.removeAllViews()

        val text = TextView(this).apply {
            text = "⭐\n\nТаңдаулылар әзірге бос.\n\nMatch бөлімінен ұнаған пайдаланушыларды таңдаулыларға қосыңыз."
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.dagdy_secondary))
            setPadding(dp(24), dp(40), dp(24), dp(40))
        }

        container.addView(text)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}