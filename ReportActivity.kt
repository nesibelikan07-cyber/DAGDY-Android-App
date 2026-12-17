package com.example.dagdy

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class ReportActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private lateinit var reasonInput: MaterialAutoCompleteTextView
    private lateinit var detailsInput: TextInputEditText
    private lateinit var sendButton: MaterialButton

    private var reportedUid = ""
    private var reportedName = ""

    private val reasons = listOf(
        "Жалған профиль",
        "Орынсыз әрекет",
        "Жалған ақпарат",
        "Келісімді бұзу",
        "Қорлау немесе әдепсіздік",
        "Басқа себеп"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report)

        // Элементтерді байланыстыру
        reasonInput = findViewById(R.id.etReportReason)
        detailsInput = findViewById(R.id.etReportDetails)
        sendButton = findViewById(R.id.btnSendReport)

        val toolbar = findViewById<MaterialToolbar>(
            R.id.reportToolbar
        )

        // Пайдаланушы мәліметтері
        reportedUid = intent.getStringExtra("reportedUid") ?: ""
        reportedName = intent.getStringExtra("reportedName")
            ?: "Белгісіз пайдаланушы"

        // Себептер тізімі
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            reasons
        )

        reasonInput.setAdapter(adapter)

        reasonInput.setOnClickListener {
            reasonInput.showDropDown()
        }

        reasonInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                reasonInput.post {
                    reasonInput.showDropDown()
                }
            }
        }

        // Toolbar артқа батырмасы
        toolbar.setNavigationOnClickListener {
            finish()
        }

        // Жүйелік Back батырмасы
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    finish()
                }
            }
        )

        // Шағым жіберу
        sendButton.setOnClickListener {
            submitReport()
        }
    }

    private fun submitReport() {

        val user = auth.currentUser

        if (user == null) {
            showMessage("Алдымен жүйеге кіріңіз")
            return
        }

        if (reportedUid.isBlank() || reportedUid == user.uid) {
            showMessage("Шағым нысанасы дұрыс көрсетілмеген")
            return
        }

        val reason = reasonInput.text.toString().trim()
        val details = detailsInput.text.toString().trim()

        if (reason !in reasons) {
            reasonInput.error = "Шағым себебін таңдаңыз"
            reasonInput.requestFocus()
            reasonInput.showDropDown()
            return
        }

        if (details.length > 1000) {
            detailsInput.error =
                "Түсініктеме 1000 таңбадан аспауы керек"
            return
        }

        sendButton.isEnabled = false
        sendButton.text = "Жіберілуде..."

        val reportData = hashMapOf(
            "reporterUid" to user.uid,
            "reportedUid" to reportedUid,
            "reportedName" to reportedName,
            "reason" to reason,
            "details" to details,
            "status" to "new",
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("reports")
            .add(reportData)
            .addOnSuccessListener {

                showMessage("Шағым сәтті жіберілді!")
                finish()
            }
            .addOnFailureListener { error ->

                sendButton.isEnabled = true
                sendButton.text = "Шағым жіберу"

                showMessage(
                    "Жіберу қатесі: ${error.localizedMessage}"
                )
            }
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_LONG
        ).show()
    }
}