package com.example.dagdy

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MyLessonsActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var uid: String

    private lateinit var upcomingContainer: LinearLayout
    private lateinit var confirmedContainer: LinearLayout
    private lateinit var pastContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_lessons)

        uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            finish()
            return
        }

        db = FirebaseFirestore.getInstance()

        upcomingContainer = findViewById(R.id.upcomingContainer)
        confirmedContainer = findViewById(R.id.confirmedContainer)
        pastContainer = findViewById(R.id.pastContainer)

        findViewById<MaterialToolbar>(R.id.lessonsToolbar)
            .setNavigationOnClickListener { finish() }

        loadLessons()
    }

    private fun loadLessons() {
        db.collection("lessons")
            .whereArrayContains("members", uid)
            .get()
            .addOnSuccessListener { result ->

                upcomingContainer.removeAllViews()
                confirmedContainer.removeAllViews()
                pastContainer.removeAllViews()

                var upcomingCount = 0
                var confirmedCount = 0
                var pastCount = 0

                for (document in result.documents) {

                    val topic = document.getString("topic")
                        ?: document.getString("skill")
                        ?: "Дағды сабағы"

                    val partnerUid = if (
                        document.getString("teacherUid") == uid
                    ) {
                        document.getString("studentUid")
                    } else {
                        document.getString("teacherUid")
                    } ?: ""

                    val date = document.getString("date") ?: "Күні белгісіз"
                    val time = document.getString("time") ?: "Уақыты белгісіз"
                    val status = document.getString("status") ?: "pending"
                    val link = document.getString("meetingLink") ?: ""

                    val card = createLessonCard(
                        topic, date, time, status, link
                    )

                    val lessonDate = parseLessonDate(date, time)
                    val isPast = lessonDate != null &&
                            lessonDate.before(Date())

                    when {
                        status == "rejected" -> Unit

                        status == "confirmed" && isPast -> {
                            pastContainer.addView(card)
                            pastCount++
                        }

                        status == "confirmed" -> {
                            confirmedContainer.addView(card)
                            confirmedCount++
                        }

                        status == "pending" -> {
                            upcomingContainer.addView(card)
                            upcomingCount++
                        }
                    }
                }

                if (upcomingCount == 0) {
                    addEmptyMessage(upcomingContainer, "Әзірге ұсынылған сабақ жоқ")
                }

                if (confirmedCount == 0) {
                    addEmptyMessage(confirmedContainer, "Расталған сабақ жоқ")
                }

                if (pastCount == 0) {
                    addEmptyMessage(pastContainer, "Өткен сабақтар жоқ")
                }
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Сабақтарды жүктеу мүмкін болмады: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun createLessonCard(
        topic: String,
        date: String,
        time: String,
        status: String,
        link: String
    ): LinearLayout {

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            background = ContextCompat.getDrawable(
                this@MyLessonsActivity,
                R.drawable.bg_lesson_card
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 12
            }
        }

        val title = TextView(this).apply {
            text = "📚 $topic"
            textSize = 17f
            setTextColor(android.graphics.Color.rgb(32, 35, 58))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }

        val dateText = TextView(this).apply {
            text = "📅 $date"
            textSize = 14f
            setTextColor(android.graphics.Color.DKGRAY)
            setPadding(0, 10, 0, 0)
        }

        val timeText = TextView(this).apply {
            text = "🕒 $time"
            textSize = 14f
            setTextColor(android.graphics.Color.DKGRAY)
            setPadding(0, 6, 0, 0)
        }

        val statusText = TextView(this).apply {
            text = when (status) {
                "confirmed" -> "✓ Расталған"
                "pending" -> "⌛ Растау күтілуде"
                else -> status
            }
            textSize = 13f
            setTextColor(
                android.graphics.Color.parseColor("#7657E8")
            )
            setPadding(0, 10, 0, 0)
        }

        card.addView(title)
        card.addView(dateText)
        card.addView(timeText)
        card.addView(statusText)

        if (link.isNotBlank()) {
            val linkText = TextView(this).apply {
                text = "🔗 $link"
                textSize = 13f
                setTextColor(
                    android.graphics.Color.parseColor("#7657E8")
                )
                setPadding(0, 8, 0, 0)
            }
            card.addView(linkText)
        }

        return card
    }

    private fun addEmptyMessage(
        container: LinearLayout,
        message: String
    ) {
        val text = TextView(this).apply {
            this.text = message
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.GRAY)
            setPadding(12, 18, 12, 18)
        }
        container.addView(text)
    }

    private fun parseLessonDate(date: String, time: String): Date? {
        val formats = listOf(
            "dd.MM.yyyy HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm",
            "MM/dd/yyyy HH:mm"
        )

        for (format in formats) {
            try {
                val parser = SimpleDateFormat(format, Locale.getDefault())
                parser.isLenient = false
                val parsed = parser.parse("$date $time")
                if (parsed != null) return parsed
            } catch (_: Exception) {
            }
        }

        return null
    }
}