package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.ImageView
import android.util.Base64
import com.bumptech.glide.Glide
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class MatchActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var matchContainer: LinearLayout

    private var currentName = "Пайдаланушы"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_match)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        matchContainer = findViewById(R.id.matchContainer)

        setupToolbar()
        setupSystemBack()

        findViewById<MaterialButton>(R.id.btnFindMatches)
            .setOnClickListener {
                findMatches()
            }

        // Басты беттен іздеу сұранысы келсе, автоматты іздеу
        val searchSkill = intent.getStringExtra("searchSkill")
        if (!searchSkill.isNullOrBlank()) {
            findMatches(searchSkill.trim())
        }
    }

    private fun setupToolbar() {
        findViewById<MaterialToolbar>(R.id.toolbar)
            .setNavigationOnClickListener {
                goHome()
            }
    }

    private fun setupSystemBack() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goHome()
                }
            }
        )
    }

    private fun goHome() {
        val intent = Intent(this, HomeActivity::class.java)
        intent.flags =
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP

        startActivity(intent)
        finish()
    }

    // Сәйкес адамдарды іздеу
    private fun findMatches(searchSkill: String? = null) {

        val currentUser = auth.currentUser

        if (currentUser == null) {
            showMessage("Алдымен жүйеге кіріңіз")
            return
        }

        showMessage("Сәйкестіктер ізделуде...")

        db.collection("users")
            .document(currentUser.uid)
            .get()
            .addOnSuccessListener { myDocument ->

                if (!myDocument.exists()) {
                    showMessage("Профиль мәліметтері табылмады.")
                    return@addOnSuccessListener
                }

                currentName =
                    myDocument.getString("fullName")
                        ?: "Пайдаланушы"

                val learnSkills =
                    (myDocument.get("skillsToLearn") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()

                // Қалыпты сәйкестік іздеу кезінде үйренетін дағды қажет
                if (searchSkill.isNullOrBlank() && learnSkills.isEmpty()) {
                    showMessage(
                        "Алдымен «Дағдылар» бөлімінде үйренгіңіз келетін дағдыларды қосыңыз."
                    )
                    return@addOnSuccessListener
                }

                db.collection("publicUsers")
                    .get()
                    .addOnSuccessListener { documents ->

                        matchContainer.removeAllViews()
                        var found = 0

                        for (document in documents) {

                            if (document.id == currentUser.uid) continue

                            val teachSkills =
                                (document.get("skillsToTeach") as? List<*>)
                                    ?.filterIsInstance<String>()
                                    ?: emptyList()

                            // Іздеу жолағынан келген сұраныс
                            val commonSkills = if (!searchSkill.isNullOrBlank()) {

                                teachSkills.filter { offered ->
                                    offered.contains(
                                        searchSkill,
                                        ignoreCase = true
                                    )
                                }

                            } else {

                                // Бұрынғы сәйкестік іздеу логикасы
                                learnSkills.filter { wanted ->
                                    teachSkills.any { offered ->
                                        offered.trim().equals(
                                            wanted.trim(),
                                            ignoreCase = true
                                        )
                                    }
                                }
                            }

                            if (commonSkills.isEmpty()) continue

                            found++

                            val partnerName =
                                document.getString("fullName")
                                    ?: "DAGDY пайдаланушысы"

                            val partnerUid =
                                document.getString("uid")
                                    ?: document.id

                            addMatchCard(
                                partnerName,
                                partnerUid,
                                commonSkills,
                                document.getString("photoBase64")
                            )
                        }

                        if (found == 0) {
                            showMessage(
                                if (!searchSkill.isNullOrBlank()) {
                                    "«$searchSkill» бойынша үйретушілер табылмады."
                                } else {
                                    "Әзірге сәйкес пайдаланушылар табылмады."
                                }
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        showMessage("Сәйкестіктерді жүктеу мүмкін болмады.")

                        Toast.makeText(
                            this,
                            "Firestore қатесі: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->
                showMessage("Өз мәліметтеріңізді жүктеу мүмкін болмады.")

                Toast.makeText(
                    this,
                    "Қате: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Табылған адам карточкасы
    private fun addMatchCard(
        partnerName: String,
        partnerUid: String,
        commonSkills: List<String>,
        photoBase64: String?
    ) {

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundResource(R.drawable.dagdy_card_bg)
            elevation = dp(3).toFloat()
        }

        // Профильдің жоғарғы бөлігі
        val profileRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Аватар
        val avatar = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(68),
                dp(68)
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_person)
            background = getDrawable(R.drawable.avatar_circle_bg)
            clipToOutline = true
        }

        if (!photoBase64.isNullOrEmpty()) {
            try {
                val imageBytes = Base64.decode(
                    photoBase64,
                    Base64.DEFAULT
                )

                Glide.with(this)
                    .load(imageBytes)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(avatar)

            } catch (_: Exception) {
                avatar.setImageResource(R.drawable.ic_person)
            }
        }

        // Пайдаланушы ақпараты
        val infoColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }

        val title = TextView(this).apply {
            text = partnerName
            textSize = 17f
            setTextColor(getColor(R.color.dagdy_navy))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }

        val subtitle = TextView(this).apply {
            text = "DAGDY қатысушысы"
            textSize = 13f
            setTextColor(getColor(R.color.dagdy_secondary))
            setPadding(0, dp(5), 0, 0)
        }

        infoColumn.addView(title)
        infoColumn.addView(subtitle)

        profileRow.addView(avatar)
        profileRow.addView(infoColumn)

        // Үйрете алатын дағдылары
        val skills = TextView(this).apply {
            text = "🎯 Үйрете алады:\n${commonSkills.joinToString(", ")}"
            textSize = 14f
            setTextColor(getColor(R.color.dagdy_text))
            setPadding(0, dp(18), 0, dp(14))
        }

        // Таңдаулылар батырмасы
        val favoriteButton = MaterialButton(this).apply {
            text = "☆ Таңдаулыларға қосу"
            isAllCaps = false

            setOnClickListener {
                toggleFavorite(partnerUid, this)
            }
        }

// Бұрын таңдаулыларға қосылғанын тексеру
        checkFavoriteStatus(partnerUid, favoriteButton)

        // Шағым жіберу батырмасы
        val reportButton = MaterialButton(this).apply {
            text = "⚑ Шағым жіберу"
            isAllCaps = false

            setBackgroundColor(
                android.graphics.Color.parseColor("#FCE8E8")
            )

            setTextColor(
                android.graphics.Color.parseColor("#B3261E")
            )

            setOnClickListener {
                val intent = Intent(
                    this@MatchActivity,
                    ReportActivity::class.java
                )

                intent.putExtra("reportedUid", partnerUid)
                intent.putExtra("reportedName", partnerName)

                startActivity(intent)
            }
        }

        // Ұсыныс жіберу батырмасы
        val requestButton = MaterialButton(this).apply {
            text = "Ұсыныс жіберу"
            isAllCaps = false

            setOnClickListener {
                sendRequest(
                    partnerUid,
                    partnerName,
                    commonSkills.first(),
                    this
                )
            }
        }

        card.addView(profileRow)
        card.addView(skills)
        card.addView(favoriteButton)
        card.addView(requestButton)
        card.addView(reportButton)

        matchContainer.addView(
            card,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(16)
            }
        )
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    // Таңдаулыларда бар-жоғын тексеру
    private fun checkFavoriteStatus(
        partnerUid: String,
        button: MaterialButton
    ) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->

                val favorites =
                    document.get("favoriteUsers") as? List<String>
                        ?: emptyList()

                val isFavorite = favorites.contains(partnerUid)

                button.text = if (isFavorite) {
                    "★ Таңдаулыларда"
                } else {
                    "☆ Таңдаулыларға қосу"
                }
            }
    }

    // Таңдаулыларға қосу немесе алып тастау
    private fun toggleFavorite(
        partnerUid: String,
        button: MaterialButton
    ) {
        val uid = auth.currentUser?.uid ?: return

        if (uid == partnerUid) return

        button.isEnabled = false

        val userRef = db.collection("users").document(uid)

        userRef.get()
            .addOnSuccessListener { document ->

                val favorites =
                    document.get("favoriteUsers") as? List<String>
                        ?: emptyList()

                val isFavorite = favorites.contains(partnerUid)

                val operation = if (isFavorite) {
                    FieldValue.arrayRemove(partnerUid)
                } else {
                    FieldValue.arrayUnion(partnerUid)
                }

                userRef.update("favoriteUsers", operation)
                    .addOnSuccessListener {

                        button.text = if (isFavorite) {
                            "☆ Таңдаулыларға қосу"
                        } else {
                            "★ Таңдаулыларда"
                        }

                        Toast.makeText(
                            this,
                            if (isFavorite)
                                "Таңдаулылардан алынды"
                            else
                                "Таңдаулыларға қосылды!",
                            Toast.LENGTH_SHORT
                        ).show()

                        button.isEnabled = true
                    }
                    .addOnFailureListener { error ->
                        button.isEnabled = true

                        Toast.makeText(
                            this,
                            "Сақтау қатесі: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->
                button.isEnabled = true

                Toast.makeText(
                    this,
                    "Мәліметті оқу мүмкін болмады: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Өтініш жіберу
    private fun sendRequest(
        partnerUid: String,
        partnerName: String,
        skill: String,
        button: MaterialButton
    ) {

        val user = auth.currentUser ?: return

        if (partnerUid == user.uid) return

        button.isEnabled = false
        button.text = "Тексерілуде..."

        db.collection("requests")
            .whereEqualTo("fromUid", user.uid)
            .whereEqualTo("toUid", partnerUid)
            .get()
            .addOnSuccessListener { documents ->

                val alreadySent = documents.any { document ->

                    val oldSkill = document.getString("skill")
                    val status = document.getString("status")

                    oldSkill.equals(skill, ignoreCase = true) &&
                            (status == "pending" || status == "accepted")
                }

                if (alreadySent) {

                    button.text = "✓ Ұсыныс жіберілді"
                    button.isEnabled = false
                    button.backgroundTintList =
                        android.content.res.ColorStateList.valueOf(
                            android.graphics.Color.parseColor("#20A779")
                        )
                    button.setTextColor(android.graphics.Color.WHITE)

                    Toast.makeText(
                        this,
                        "Бұл дағды бойынша белсенді ұсыныс бұрын жіберілген.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@addOnSuccessListener
                }

                val requestData = hashMapOf(
                    "fromUid" to user.uid,
                    "toUid" to partnerUid,
                    "fromName" to currentName,
                    "toName" to partnerName,
                    "skill" to skill,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp()
                )

                db.collection("requests")
                    .add(requestData)
                    .addOnSuccessListener {

                        button.text = "✓ Ұсыныс жіберілді"
                        button.isEnabled = false
                        button.backgroundTintList =
                            android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor("#20A779")
                            )
                        button.setTextColor(android.graphics.Color.WHITE)

                        Toast.makeText(
                            this,
                            "Ұсыныс сәтті жіберілді!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    .addOnFailureListener { error ->

                        button.isEnabled = true
                        button.text = "Ұсыныс жіберу"

                        Toast.makeText(
                            this,
                            "Ұсыныс жіберілмеді: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->

                button.isEnabled = true
                button.text = "Ұсыныс жіберу"

                Toast.makeText(
                    this,
                    "Тексеру қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun showMessage(message: String) {
        val text = TextView(this).apply {
            this.text = message
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.dagdy_secondary))
            setPadding(12, 24, 12, 24)
        }

        matchContainer.removeAllViews()
        matchContainer.addView(text)
    }
}