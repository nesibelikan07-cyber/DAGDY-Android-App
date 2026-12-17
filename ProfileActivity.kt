package com.example.dagdy

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import android.graphics.Color
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.io.ByteArrayOutputStream

class ProfileActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var ivProfileAvatar: ImageView

    private var currentName = "Пайдаланушы"

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) saveAvatar(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        ivProfileAvatar = findViewById(R.id.ivProfileAvatar)

        setupBottomNavigation()
        setupLogout()

        ivProfileAvatar.setOnClickListener {
            imagePicker.launch("image/*")
        }

        loadProfile()
        loadTrustRating()
        loadReviews()
    }

    private fun loadTrustRating() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return

        FirebaseFirestore.getInstance()
            .collection("ratings")
            .whereEqualTo("reviewedUid", uid)
            .get()
            .addOnSuccessListener { snapshot ->

                val ratings = snapshot.documents.mapNotNull {
                    it.getLong("stars")?.toInt()
                }

                val count = ratings.size
                val average = if (count > 0) {
                    ratings.average()
                } else {
                    0.0
                }

                findViewById<TextView>(R.id.tvAverageRating).text =
                    if (count > 0) String.format(Locale.US, "%.1f", average) else "—"

                findViewById<TextView>(R.id.tvRatingStars).text =
                    if (count > 0) "★".repeat(average.toInt().coerceIn(1, 5)) else "Баға жоқ"

                findViewById<TextView>(R.id.tvRatingCount).text =
                    "$count пікір"
            }
            .addOnFailureListener {
                Toast.makeText(this, "Рейтингті жүктеу мүмкін болмады", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadReviews() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val container = findViewById<LinearLayout>(R.id.reviewsContainer)

        container.removeAllViews()

        FirebaseFirestore.getInstance()
            .collection("ratings")
            .whereEqualTo("reviewedUid", uid)
            .get()
            .addOnSuccessListener { snapshot ->

                if (snapshot.isEmpty) {
                    val emptyText = TextView(this).apply {
                        text = "Әзірге пікірлер жоқ"
                        textSize = 14f
                        setTextColor(Color.GRAY)
                        setPadding(8, 16, 8, 16)
                    }
                    container.addView(emptyText)
                    return@addOnSuccessListener
                }

                snapshot.documents
                    .sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L }
                    .forEach { document ->

                        val stars = document.getLong("stars")?.toInt() ?: 0
                        val comment = document.getString("comment").orEmpty()
                        val reviewerUid = document.getString("reviewerUid").orEmpty()

                        FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(reviewerUid)
                            .get()
                            .addOnSuccessListener { userDoc ->

                                val reviewerName =
                                    userDoc.getString("fullName") ?: "DAGDY пайдаланушысы"

                                val reviewCard = LinearLayout(this).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(16, 12, 16, 12)
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        setColor(Color.WHITE)
                                        cornerRadius = 20f
                                        setStroke(1, Color.LTGRAY)
                                    }
                                }

                                val nameView = TextView(this).apply {
                                    text = reviewerName
                                    textSize = 15f
                                    setTextColor(Color.rgb(32, 35, 58))
                                    setTypeface(null, android.graphics.Typeface.BOLD)
                                }

                                val starsView = TextView(this).apply {
                                    text = "★".repeat(stars.coerceIn(0, 5))
                                    textSize = 18f
                                    setTextColor(Color.rgb(255, 180, 0))
                                }

                                val commentView = TextView(this).apply {
                                    text = if (comment.isBlank()) "Пікір қалдырылмаған" else comment
                                    textSize = 14f
                                    setTextColor(Color.DKGRAY)
                                }

                                reviewCard.addView(nameView)
                                reviewCard.addView(starsView)
                                reviewCard.addView(commentView)

                                val params = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply {
                                    bottomMargin = 12
                                }

                                container.addView(reviewCard, params)
                            }
                    }
            }
    }

    private fun loadProfile() {
        val user = auth.currentUser

        if (user == null) {
            openLogin()
            return
        }

        db.collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->

                if (!document.exists()) {
                    Toast.makeText(
                        this,
                        "Профиль мәліметтері табылмады",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                currentName =
                    document.getString("fullName") ?: "Пайдаланушы"

                findViewById<TextView>(R.id.tvProfileName).text =
                    currentName

                findViewById<TextView>(R.id.tvProfileEmail).text =
                    document.getString("email") ?: user.email ?: ""

                findViewById<TextView>(R.id.tvProfilePoints).text =
                    (document.getLong("skillPoints") ?: 0).toString()

                // Үйрететін дағдылар
                val teachSkills =
                    document.get("skillsToTeach") as? List<*>
                        ?: emptyList<Any>()

                findViewById<TextView>(R.id.tvTeachSkills).text =
                    if (teachSkills.isEmpty()) {
                        "Дағдылар әзірге қосылмаған"
                    } else {
                        teachSkills.joinToString(" • ")
                    }

                // Үйренгісі келетін дағдылар
                val learnSkills =
                    document.get("skillsToLearn") as? List<*>
                        ?: emptyList<Any>()

                findViewById<TextView>(R.id.tvLearnSkills).text =
                    if (learnSkills.isEmpty()) {
                        "Дағдылар әзірге қосылмаған"
                    } else {
                        learnSkills.joinToString(" • ")
                    }

                val avatar = document.getString("photoBase64")

                if (!avatar.isNullOrEmpty()) {
                    showAvatar(avatar)
                } else {
                    ivProfileAvatar.setImageResource(
                        R.drawable.ic_person
                    )
                }

                loadCompletedLessons(user.uid)
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Профильді жүктеу қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Аяқталған сабақтар санын есептеу
    private fun loadCompletedLessons(uid: String) {

        val teacherQuery = db.collection("lessons")
            .whereEqualTo("teacherUid", uid)
            .get()

        val studentQuery = db.collection("lessons")
            .whereEqualTo("studentUid", uid)
            .get()

        com.google.android.gms.tasks.Tasks
            .whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(
                teacherQuery,
                studentQuery
            )
            .addOnSuccessListener { results ->

                // Екі сұраныстың нәтижесін біріктіру
                val documents = results
                    .flatMap { it.documents }
                    .distinctBy { it.id }

                // Аяқталған сабақтарды есептеу
                val completedCount = documents.count { document ->

                    val status = document.getString("status")

                    status == "completed" || status == "confirmed"
                }

                findViewById<TextView>(
                    R.id.tvCompletedLessons
                ).text = completedCount.toString()

            }
            .addOnFailureListener { error ->

                findViewById<TextView>(
                    R.id.tvCompletedLessons
                ).text = "—"

                android.util.Log.e(
                    "DAGDY_LESSONS",
                    "Сабақтарды жүктеу қатесі",
                    error
                )

                Toast.makeText(
                    this,
                    "Сабақтарды жүктеу қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun setupLogout() {
        findViewById<MaterialButton>(R.id.btnLogout)
            .setOnClickListener {
                logout()
            }
    }

    private fun logout() {
        auth.signOut()

        val intent = Intent(this, MainActivity::class.java)
        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    private fun openLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    private fun saveAvatar(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()

            if (originalBitmap == null) {
                Toast.makeText(
                    this,
                    "Суретті ашу мүмкін болмады",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            val scaledBitmap = Bitmap.createScaledBitmap(
                originalBitmap,
                300,
                300,
                true
            )

            val outputStream = ByteArrayOutputStream()

            scaledBitmap.compress(
                Bitmap.CompressFormat.JPEG,
                55,
                outputStream
            )

            val imageBytes = outputStream.toByteArray()

            if (imageBytes.size > 500 * 1024) {
                Toast.makeText(
                    this,
                    "Сурет көлемі тым үлкен",
                    Toast.LENGTH_LONG
                ).show()

                if (scaledBitmap !== originalBitmap) {
                    scaledBitmap.recycle()
                }
                originalBitmap.recycle()
                return
            }

            val base64Image = Base64.encodeToString(
                imageBytes,
                Base64.NO_WRAP
            )

            uploadAvatarToFirestore(base64Image)

            if (scaledBitmap !== originalBitmap) {
                scaledBitmap.recycle()
            }
            originalBitmap.recycle()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Суретті өңдеу қатесі: ${e.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun uploadAvatarToFirestore(base64Image: String) {
        val uid = auth.currentUser?.uid ?: return

        val userData = hashMapOf<String, Any>(
            "photoBase64" to base64Image
        )

        val publicData = hashMapOf<String, Any>(
            "photoBase64" to base64Image,
            "fullName" to currentName,
            "uid" to uid
        )

        val batch = db.batch()

        batch.set(
            db.collection("users").document(uid),
            userData,
            SetOptions.merge()
        )

        batch.set(
            db.collection("publicUsers").document(uid),
            publicData,
            SetOptions.merge()
        )

        batch.commit()
            .addOnSuccessListener {
                showAvatar(base64Image)

                Toast.makeText(
                    this,
                    "Аватар сәтті жаңартылды!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Сақтау қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun showAvatar(base64Image: String) {
        try {
            val imageBytes = Base64.decode(
                base64Image,
                Base64.DEFAULT
            )

            Glide.with(this)
                .load(imageBytes)
                .circleCrop()
                .placeholder(R.drawable.ic_person)
                .error(R.drawable.ic_person)
                .into(ivProfileAvatar)

        } catch (_: Exception) {
            ivProfileAvatar.setImageResource(R.drawable.ic_person)
        }
    }

    private fun setupBottomNavigation() {
        val bottomNavigation =
            findViewById<BottomNavigationView>(R.id.bottomNavigation)

        bottomNavigation.selectedItemId = R.id.navProfile

        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.navHome -> {
                    navigateTo(HomeActivity::class.java)
                    true
                }

                R.id.navSkills -> {
                    navigateTo(SkillsActivity::class.java)
                    true
                }

                R.id.navChats -> {
                    navigateTo(ChatsActivity::class.java)
                    true
                }

                R.id.navProfile -> true
                else -> false
            }
        }
    }

    private fun navigateTo(activity: Class<*>) {
        startActivity(Intent(this, activity))
        finish()
    }
}