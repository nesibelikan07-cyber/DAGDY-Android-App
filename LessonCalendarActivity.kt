package com.example.dagdy

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class LessonCalendarActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private lateinit var tvPartner: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvTime: TextView
    private lateinit var etTopic: EditText
    private lateinit var etLink: EditText
    private lateinit var btnSave: MaterialButton

    private var selectedDate = ""
    private var selectedTime = ""

    private var requestId = ""
    private var partnerUid = ""
    private var partnerName = ""
    private var skill = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lesson_calendar)

        requestId = intent.getStringExtra("requestId") ?: ""
        partnerUid = intent.getStringExtra("partnerUid") ?: ""
        partnerName = intent.getStringExtra("partnerName") ?: "Пайдаланушы"
        skill = intent.getStringExtra("skill") ?: "Дағды"

        if (requestId.isBlank() || partnerUid.isBlank()) {
            Toast.makeText(this, "Сұраныс мәліметтері табылмады", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        tvPartner = findViewById(R.id.tvLessonPartner)
        tvDate = findViewById(R.id.tvLessonDate)
        tvTime = findViewById(R.id.tvLessonTime)
        etTopic = findViewById(R.id.etLessonTopic)
        etLink = findViewById(R.id.etMeetingLink)
        btnSave = findViewById(R.id.btnSaveLesson)

        tvPartner.text = "Серіктес: $partnerName\nДағды: $skill"
        etTopic.setText(skill)

        findViewById<View>(R.id.btnChooseDate).setOnClickListener {
            chooseDate()
        }

        findViewById<View>(R.id.btnChooseTime).setOnClickListener {
            chooseTime()
        }

        btnSave.setOnClickListener {
            saveLesson()
        }

        loadExistingLesson()
    }

    private fun chooseDate() {
        val calendar = Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, day ->
                val selected = Calendar.getInstance().apply {
                    set(year, month, day, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                if (selected.timeInMillis < startOfToday()) {
                    Toast.makeText(this, "Өткен күнді таңдауға болмайды", Toast.LENGTH_SHORT).show()
                    return@DatePickerDialog
                }

                selectedDate = SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.getDefault()
                ).format(selected.time)

                tvDate.text = SimpleDateFormat(
                    "dd MMMM yyyy",
                    Locale("kk")
                ).format(selected.time)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = startOfToday()
        }.show()
    }

    private fun chooseTime() {
        val calendar = Calendar.getInstance()

        TimePickerDialog(
            this,
            { _, hour, minute ->
                selectedTime = String.format(
                    Locale.getDefault(),
                    "%02d:%02d",
                    hour,
                    minute
                )
                tvTime.text = selectedTime
            },
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            true
        ).show()
    }

    private fun startOfToday(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun saveLesson() {
        val uid = auth.currentUser?.uid ?: return

        val topic = etTopic.text.toString().trim()
        val link = etLink.text.toString().trim()

        if (selectedDate.isBlank()) {
            Toast.makeText(this, "Сабақ күнін таңда", Toast.LENGTH_SHORT).show()
            return
        }

        if (selectedTime.isBlank()) {
            Toast.makeText(this, "Сабақ уақытын таңда", Toast.LENGTH_SHORT).show()
            return
        }

        if (topic.isBlank()) {
            etTopic.error = "Сабақ тақырыбын енгіз"
            return
        }

        btnSave.isEnabled = false

        val lessonRef = db.collection("lessons").document(requestId)

        db.collection("requests").document(requestId)
            .get()
            .addOnSuccessListener { request ->

                val fromUid = request.getString("fromUid") ?: ""
                val toUid = request.getString("toUid") ?: ""

                if (!request.exists() ||
                    request.getString("status") != "accepted" ||
                    uid != fromUid && uid != toUid
                ) {
                    btnSave.isEnabled = true
                    Toast.makeText(
                        this,
                        "Бұл сабақ ұсынысын жасауға рұқсат жоқ",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addOnSuccessListener
                }

                val data = hashMapOf<String, Any>(
                    "requestId" to requestId,
                    "teacherUid" to uid,
                    "studentUid" to partnerUid,
                    "members" to listOf(uid, partnerUid),
                    "skill" to skill,
                    "topic" to topic,
                    "date" to selectedDate,
                    "time" to selectedTime,
                    "meetingLink" to link,
                    "status" to "pending",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )

                db.runTransaction { transaction ->
                    val existing = transaction.get(lessonRef)

                    if (existing.exists()) {
                        val oldStatus = existing.getString("status")
                        val oldCreator = existing.getString("createdBy")

                        if (oldStatus == "confirmed") {
                            throw Exception("Бұл сабақ әлдеқашан расталған")
                        }

                        if (oldCreator != uid) {
                            throw Exception("Сабақты тек оны ұсынған адам өзгерте алады")
                        }
                    }

                    transaction.set(lessonRef, data)
                }.addOnSuccessListener {
                    Toast.makeText(
                        this,
                        "Сабақ ұсынысы жіберілді!",
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                }.addOnFailureListener { error ->
                    btnSave.isEnabled = true
                    Toast.makeText(
                        this,
                        "Сақтау қатесі: ${error.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .addOnFailureListener { error ->
                btnSave.isEnabled = true
                Toast.makeText(
                    this,
                    "Сұранысты тексеру қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun loadExistingLesson() {
        db.collection("lessons").document(requestId)
            .get()
            .addOnSuccessListener { lesson ->
                if (!lesson.exists()) return@addOnSuccessListener

                selectedDate = lesson.getString("date") ?: ""
                selectedTime = lesson.getString("time") ?: ""

                if (selectedDate.isNotBlank()) {
                    try {
                        val date = SimpleDateFormat(
                            "yyyy-MM-dd",
                            Locale.getDefault()
                        ).parse(selectedDate)

                        if (date != null) {
                            tvDate.text = SimpleDateFormat(
                                "dd MMMM yyyy",
                                Locale("kk")
                            ).format(date)
                        }
                    } catch (_: Exception) {
                        tvDate.text = selectedDate
                    }
                }

                tvTime.text = selectedTime
                etTopic.setText(lesson.getString("topic") ?: skill)
                etLink.setText(lesson.getString("meetingLink") ?: "")

                if (lesson.getString("createdBy") != auth.currentUser?.uid ||
                    lesson.getString("status") == "confirmed"
                ) {
                    btnSave.visibility = View.GONE
                }
            }
    }
}