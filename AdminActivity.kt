package com.example.dagdy

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class AdminActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private lateinit var reportContainer: LinearLayout
    private lateinit var infoText: TextView

    private var reportsListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_admin)

        reportContainer = findViewById(R.id.reportContainer)
        infoText = findViewById(R.id.tvAdminInfo)

        findViewById<MaterialToolbar>(R.id.adminToolbar)
            .setNavigationOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    finish()
                }
            }
        )

        checkAdminAccess()
    }

    private fun checkAdminAccess() {
        val user = auth.currentUser

        if (user == null) {
            showMessage("Алдымен жүйеге кіріңіз")
            finish()
            return
        }

        infoText.text = "Әкімші рұқсаты тексерілуде..."

        db.collection("admins")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists() &&
                    document.getBoolean("enabled") == true
                ) {
                    infoText.text = "Келіп түскен шағымдар"
                    listenReports()
                } else {
                    showMessage("Бұл бөлімге кіруге рұқсатыңыз жоқ")
                    finish()
                }
            }
            .addOnFailureListener {
                showMessage("Әкімші рұқсатын тексеру мүмкін болмады")
                finish()
            }
    }

    private fun listenReports() {
        reportsListener?.remove()

        reportsListener = db.collection("reports")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    showMessage("Шағымдарды жүктеу қатесі: ${error.localizedMessage}")
                    return@addSnapshotListener
                }

                reportContainer.removeAllViews()

                val documents = snapshot?.documents ?: emptyList()

                if (documents.isEmpty()) {
                    addEmptyMessage("Әзірге шағымдар жоқ")
                    return@addSnapshotListener
                }

                infoText.text = "Барлық шағым саны: ${documents.size}"

                documents.forEach { document ->
                    val reportId = document.id
                    val reporterUid =
                        document.getString("reporterUid") ?: "Белгісіз"
                    val reportedUid =
                        document.getString("reportedUid") ?: "Белгісіз"
                    val reportedName =
                        document.getString("reportedName") ?: "Белгісіз"
                    val reason =
                        document.getString("reason") ?: "Көрсетілмеген"
                    val details =
                        document.getString("details") ?: "Түсініктеме жоқ"
                    val status =
                        document.getString("status") ?: "new"

                    addReportCard(
                        reportId = reportId,
                        reporterUid = reporterUid,
                        reportedUid = reportedUid,
                        reportedName = reportedName,
                        reason = reason,
                        details = details,
                        status = status
                    )
                }
            }
    }

    private fun addReportCard(
        reportId: String,
        reporterUid: String,
        reportedUid: String,
        reportedName: String,
        reason: String,
        details: String,
        status: String
    ) {
        val card = MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = dp(2).toFloat()
            setCardBackgroundColor(Color.WHITE)
            strokeWidth = dp(1)
            strokeColor = Color.parseColor("#E8E5F0")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(14))
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        content.addView(makeText("Шағым: $reason", 18, true))
        content.addView(makeText("Кімге қатысты: $reportedName", 15))
        content.addView(makeText("Түсініктеме: $details", 14))
        content.addView(makeText("Жіберуші UID: $reporterUid", 12))
        content.addView(makeText("Пайдаланушы UID: $reportedUid", 12))

        val statusLabel = makeText(
            "Мәртебесі: ${statusLabel(status)}",
            14,
            true
        )
        statusLabel.setTextColor(Color.parseColor("#7657E8"))
        content.addView(statusLabel)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        buttonRow.addView(makeStatusButton(
            "Қаралуда",
            "reviewing",
            reportId
        ))

        buttonRow.addView(makeStatusButton(
            "Шешілді",
            "resolved",
            reportId
        ))

        buttonRow.addView(makeStatusButton(
            "Қабылданбады",
            "rejected",
            reportId
        ))

        content.addView(buttonRow)
        card.addView(content)
        reportContainer.addView(card)
    }

    private fun makeStatusButton(
        title: String,
        status: String,
        reportId: String
    ): MaterialButton {

        return MaterialButton(this).apply {
            text = title
            isAllCaps = false
            textSize = 10f
            setPadding(dp(4), 0, dp(4), 0)

            layoutParams = LinearLayout.LayoutParams(
                0,
                dp(44),
                1f
            ).apply {
                setMargins(dp(2), dp(12), dp(2), 0)
            }

            setOnClickListener {
                updateReportStatus(reportId, status)
            }
        }
    }

    private fun updateReportStatus(
        reportId: String,
        status: String
    ) {
        val user = auth.currentUser ?: return

        val updates = hashMapOf<String, Any>(
            "status" to status,
            "reviewedBy" to user.uid,
            "reviewedAt" to FieldValue.serverTimestamp()
        )

        db.collection("reports")
            .document(reportId)
            .update(updates)
            .addOnSuccessListener {
                showMessage("Шағым мәртебесі жаңартылды")
            }
            .addOnFailureListener { error ->
                showMessage(
                    "Өзгерту қатесі: ${error.localizedMessage}"
                )
            }
    }

    private fun addEmptyMessage(message: String) {
        val text = makeText(message, 16, true)
        text.gravity = Gravity.CENTER
        text.setPadding(0, dp(40), 0, dp(40))
        reportContainer.addView(text)
    }

    private fun makeText(
        value: String,
        size: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(Color.parseColor("#20233A"))
            if (bold) {
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            setPadding(0, dp(5), 0, dp(5))
        }
    }

    private fun statusLabel(status: String): String {
        return when (status) {
            "new" -> "Жаңа"
            "reviewing" -> "Қаралуда"
            "resolved" -> "Шешілді"
            "rejected" -> "Қабылданбады"
            else -> status
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        reportsListener?.remove()
        super.onDestroy()
    }
}