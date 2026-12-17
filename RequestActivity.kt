package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.Manifest
import androidx.activity.OnBackPressedCallback
import android.os.Build
import android.text.InputFilter
import android.view.Gravity
import android.widget.EditText
import android.widget.RatingBar
import androidx.appcompat.app.AlertDialog
import com.google.firebase.firestore.FieldValue
import android.content.pm.PackageManager
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import android.content.ActivityNotFoundException
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class RequestActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var container: LinearLayout



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_requests)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(
            R.id.toolbar
        )

        // Toolbar артқа батырмасы
        toolbar.setNavigationOnClickListener {
            goToHome()
        }

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        container = findViewById(R.id.requestContainer)

        // Android 13+ хабарландыру рұқсаты
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                200
            )
        }

        loadRequests()

        // Телефонның жүйелік Back батырмасы
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goToHome()
                }
            }
        )
    }

    private fun goToHome() {
        val intent = Intent(this, HomeActivity::class.java)

        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP

        startActivity(intent)
        finish()
    }

    override fun onResume() {
        super.onResume()
        if (::container.isInitialized) loadRequests()
    }

    private fun openLessonCalendar(
        requestId: String,
        partnerUid: String,
        partnerName: String,
        skill: String
    ) {
        val intent = Intent(this, LessonCalendarActivity::class.java)

        intent.putExtra("requestId", requestId)
        intent.putExtra("partnerUid", partnerUid)
        intent.putExtra("partnerName", partnerName)
        intent.putExtra("skill", skill)

        startActivity(intent)
    }

    // Барлық ұсыныстарды жүктеу
    private fun loadRequests() {

        val uid = auth.currentUser?.uid ?: return

        showMessage("Ұсыныстар жүктелуде...")

        db.collection("requests")
            .whereEqualTo("toUid", uid)
            .get()
            .addOnSuccessListener { received ->

                db.collection("requests")
                    .whereEqualTo("fromUid", uid)
                    .get()
                    .addOnSuccessListener { sent ->

                        val all = (received.documents + sent.documents)
                            .distinctBy { it.id }
                            .sortedByDescending { doc ->
                                val createdAt = doc.get("createdAt")

                                when (createdAt) {
                                    is com.google.firebase.Timestamp ->
                                        createdAt.toDate().time

                                    is Number ->
                                        createdAt.toLong()

                                    else -> 0L
                                }
                            }

                        container.removeAllViews()

                        if (all.isEmpty()) {
                            showMessage("Әзірге ұсыныстар жоқ")
                            return@addOnSuccessListener
                        }

                        all.forEach { doc ->

                            val isReceiver =
                                doc.getString("toUid") == uid

                            val partnerUid =
                                if (isReceiver) {
                                    doc.getString("fromUid") ?: ""
                                } else {
                                    doc.getString("toUid") ?: ""
                                }

                            val partnerName =
                                if (isReceiver) {
                                    doc.getString("fromName")
                                        ?: "Пайдаланушы"
                                } else {
                                    doc.getString("toName")
                                        ?: "Пайдаланушы"
                                }

                            val currentStatus = doc.getString("status") ?: "pending"

                            if (currentStatus == "completed" &&
                                !(doc.getBoolean("rewarded") ?: false)
                            ) {
                                awardPoints(doc.id)
                            }

                            addRequestCard(
                                id = doc.id,
                                partnerUid = partnerUid,
                                name = partnerName,
                                skill = doc.getString("skill") ?: "Дағды",
                                status = currentStatus,
                                isReceiver = isReceiver,
                                fromConfirmed =
                                    doc.getBoolean("fromConfirmed") ?: false,
                                toConfirmed =
                                    doc.getBoolean("toConfirmed") ?: false,
                                rewarded =
                                    doc.getBoolean("rewarded") ?: false
                            )
                        }
                    }
                    .addOnFailureListener {
                        showMessage(
                            "Жіберілген ұсыныстар қатесі: ${it.localizedMessage}"
                        )
                    }
            }
            .addOnFailureListener {
                showMessage(
                    "Келген ұсыныстар қатесі: ${it.localizedMessage}"
                )
            }
    }

    // Ұсыныс карточкасын құру
    private fun addRequestCard(
        id: String,
        partnerUid: String,
        name: String,
        skill: String,
        status: String,
        isReceiver: Boolean,
        fromConfirmed: Boolean,
        toConfirmed: Boolean,
        rewarded: Boolean
    ) {

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundResource(R.drawable.dagdy_card_bg)
        }

        val title = TextView(this).apply {
            text = "👤 $name"
            textSize = 18f
            setTextColor(getColor(R.color.dagdy_navy))
        }

        val skillText = TextView(this).apply {
            text = "🎯 Дағды: $skill"
            textSize = 15f
            setPadding(0, 12, 0, 12)
            setTextColor(getColor(R.color.dagdy_text))
        }

        val statusText = TextView(this).apply {
            text = "📌 Күйі: ${getStatusText(status)}"
            textSize = 15f
            setTextColor(getColor(R.color.dagdy_primary))
        }

        card.addView(title)
        card.addView(skillText)
        card.addView(statusText)

        when (status) {

            "pending" -> {

                if (isReceiver) {

                    addButton(card, "Қабылдау") {
                        updateStatus(id, "accepted")
                    }

                    addButton(card, "Бас тарту") {
                        updateStatus(id, "rejected")
                    }

                } else {
                    addInfo(card, "Ұсынысыңыздың қабылдануын күтуде")
                }
            }

            "accepted" -> {

                val myConfirmed =
                    if (isReceiver) toConfirmed else fromConfirmed

                val otherConfirmed =
                    if (isReceiver) fromConfirmed else toConfirmed

                addInfo(
                    card,
                    "Сіздің растауыңыз: ${
                        if (myConfirmed) "✓ Расталды" else "Күтілуде"
                    }"
                )

                addInfo(
                    card,
                    "Екінші тарап: ${
                        if (otherConfirmed) "✓ Растады" else "Күтілуде"
                    }"
                )

                addButton(card, "📅 Сабақ жоспарлау") {
                    openLessonCalendar(
                        id,
                        partnerUid,
                        name,
                        skill
                    )
                }

                addButton(card, "Чатқа өту") {
                    openChat(id, name, partnerUid)
                }

                loadLessonForCard(card, id, partnerUid)

                if (!myConfirmed) {
                    addButton(card, "Алмасуды аяқтадым") {
                        confirmCompletion(id)
                    }
                }
            }

            "completed" -> {

                addInfo(card, "✓ Алмасу екі тараптан да расталды!")

                addButton(card, "Чатқа өту") {
                    openChat(id, name, partnerUid)
                }

                if (rewarded) {
                    addInfo(
                        card,
                        "🏆 Әр қатысушыға 10 ұпай есептелді"
                    )
                } else {
                    addInfo(card, "Ұпай есептелуі күтілуде")
                }

                // Бағалау батырмасын тексеру
                loadRatingStatus(card, id, partnerUid)
            }

            "rejected" -> {
                addInfo(card, "Бұл ұсыныстан бас тартылды")
            }

            else -> {
                addInfo(card, "Ұсыныс күйі: $status")
            }
        }

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 20
        }

        container.addView(card, params)
    }

    // Батырма қосу
    private fun addButton(
        card: LinearLayout,
        label: String,
        action: () -> Unit
    ) {

        val button = MaterialButton(this).apply {
            text = label
            setOnClickListener {
                action()
            }
        }

        card.addView(button)
    }

    // Ақпараттық мәтін
    private fun addInfo(
        card: LinearLayout,
        message: String
    ) {

        val text = TextView(this).apply {
            this.text = message
            textSize = 14f
            setPadding(0, 12, 0, 8)
            setTextColor(getColor(R.color.dagdy_secondary))
        }

        card.addView(text)
    }

    // Ұсынысты қабылдау немесе бас тарту
    private fun updateStatus(
        id: String,
        status: String
    ) {
        val uid = auth.currentUser?.uid ?: return

        val requestRef = db.collection("requests").document(id)
        val chatRef = db.collection("chats").document("request_$id")

        // 1. Алдымен өтінімді қабылдау немесе бас тарту
        db.runTransaction { transaction ->

            val request = transaction.get(requestRef)

            if (!request.exists()) {
                throw Exception("Өтінім табылмады")
            }

            val fromUid = request.getString("fromUid") ?: ""
            val toUid = request.getString("toUid") ?: ""
            val currentStatus = request.getString("status") ?: ""

            if (uid != toUid || currentStatus != "pending") {
                throw Exception("Бұл ұсынысты қабылдауға рұқсат жоқ")
            }

            if (fromUid.isBlank() || toUid.isBlank()) {
                throw Exception("Қатысушылар туралы мәлімет жоқ")
            }

            transaction.update(requestRef, "status", status)

            Pair(fromUid, toUid)

        }.addOnSuccessListener { participants ->

            // Бас тартылған жағдайда чат құрылмайды
            if (status == "rejected") {
                Toast.makeText(
                    this,
                    "Ұсыныстан бас тартылды",
                    Toast.LENGTH_SHORT
                ).show()

                loadRequests()
                return@addOnSuccessListener
            }

            val fromUid = participants.first
            val toUid = participants.second

            // 2. Чат бұрыннан бар ма?
            chatRef.get()
                .addOnSuccessListener { existingChat ->

                    if (existingChat.exists()) {
                        Toast.makeText(
                            this,
                            "Ұсыныс қабылданды! Чат дайын.",
                            Toast.LENGTH_SHORT
                        ).show()

                        loadRequests()
                        return@addOnSuccessListener
                    }

                    // 3. Жаңа чат құру
                    val chatData = hashMapOf<String, Any>(
                        "requestId" to id,
                        "fromUid" to fromUid,
                        "toUid" to toUid,
                        "fromName" to "Пайдаланушы",
                        "toName" to "Пайдаланушы",
                        "skill" to "Дағды",
                        "members" to listOf(fromUid, toUid),
                        "createdAt" to System.currentTimeMillis(),
                        "lastMessage" to "",
                        "lastMessageAt" to System.currentTimeMillis()
                    )

                    chatRef.set(chatData)
                        .addOnSuccessListener {

                            Toast.makeText(
                                this,
                                "Ұсыныс қабылданды! Чат құрылды.",
                                Toast.LENGTH_LONG
                            ).show()

                            loadRequests()
                        }
                        .addOnFailureListener { error ->
                            Toast.makeText(
                                this,
                                "Чат құру қатесі: ${error.localizedMessage}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
                .addOnFailureListener { error ->
                    Toast.makeText(
                        this,
                        "Чатты тексеру қатесі: ${error.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }

        }.addOnFailureListener { error ->

            Toast.makeText(
                this,
                "Өтінімді қабылдау қатесі: ${error.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Чатқа өту
    private fun openChat(
        id: String,
        partnerName: String,
        partnerUid: String
    ) {

        val intent = Intent(this, ChatActivity::class.java)

        intent.putExtra("chatId", "request_$id")
        intent.putExtra("partnerName", partnerName)
        intent.putExtra("partnerUid", partnerUid)

        startActivity(intent)
    }

    // Алмасуды екі тараптан растау
    private fun confirmCompletion(id: String) {

        val uid = auth.currentUser?.uid ?: return
        val requestRef = db.collection("requests").document(id)

        db.runTransaction { transaction ->

            val request = transaction.get(requestRef)

            if (!request.exists()) {
                throw Exception("Ұсыныс табылмады")
            }

            val fromUid = request.getString("fromUid") ?: ""
            val toUid = request.getString("toUid") ?: ""
            val status = request.getString("status") ?: ""

            if (uid != fromUid && uid != toUid) {
                throw Exception("Бұл ұсыныс сізге тиесілі емес")
            }

            if (status != "accepted") {
                throw Exception("Алмасу аяқтауға дайын емес")
            }

            val fromConfirmed =
                request.getBoolean("fromConfirmed") ?: false

            val toConfirmed =
                request.getBoolean("toConfirmed") ?: false

            val isSender = uid == fromUid

            if (isSender && fromConfirmed) {
                throw Exception("Сіз бұрын растадыңыз")
            }

            if (!isSender && toConfirmed) {
                throw Exception("Сіз бұрын растадыңыз")
            }

            val updates = mutableMapOf<String, Any>()

            if (isSender) {
                updates["fromConfirmed"] = true
            } else {
                updates["toConfirmed"] = true
            }

            val newFrom = if (isSender) true else fromConfirmed
            val newTo = if (!isSender) true else toConfirmed

            updates["status"] =
                if (newFrom && newTo) "completed" else "accepted"

            transaction.update(requestRef, updates)

        }.addOnSuccessListener {

            // Хабарлама шығарылмайды
            loadRequests()

        }.addOnFailureListener { error ->

            Toast.makeText(
                this,
                "Растау қатесі: ${error.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun awardPoints(requestId: String) {

        val uid = auth.currentUser?.uid ?: return

        val requestRef = db.collection("requests")
            .document(requestId)

        val userRef = db.collection("users")
            .document(uid)

        val rewardRef = db.collection("pointRewards")
            .document("${requestId}_$uid")

        db.runTransaction { transaction ->

            val request = transaction.get(requestRef)
            val reward = transaction.get(rewardRef)
            val user = transaction.get(userRef)

            if (!request.exists()) {
                throw Exception("Өтінім табылмады")
            }

            if (request.getString("status") != "completed") {
                return@runTransaction false
            }

            val fromUid = request.getString("fromUid") ?: ""
            val toUid = request.getString("toUid") ?: ""

            if (uid != fromUid && uid != toUid) {
                throw Exception("Бұл марапат сізге арналмаған")
            }

            if (reward.exists()) {
                return@runTransaction false
            }

            if (!user.exists()) {
                throw Exception("Пайдаланушы профилі табылмады")
            }

            val currentPoints = user.getLong("skillPoints") ?: 0L

            transaction.update(
                userRef,
                "skillPoints",
                currentPoints + 10L
            )

            transaction.set(
                rewardRef,
                mapOf(
                    "requestId" to requestId,
                    "userId" to uid,
                    "points" to 10,
                    "createdAt" to System.currentTimeMillis()
                )
            )

            true

        }.addOnSuccessListener { awarded ->

            if (awarded) {
                Toast.makeText(
                    this,
                    "🏆 Сізге 10 ұпай қосылды!",
                    Toast.LENGTH_LONG
                ).show()
            }

        }.addOnFailureListener { error ->

            Toast.makeText(
                this,
                "Ұпай қосу қатесі: ${error.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun loadRatingStatus(
        card: LinearLayout,
        requestId: String,
        partnerUid: String
    ) {
        val uid = auth.currentUser?.uid ?: return

        val ratingId = "${requestId}_$uid"

        db.collection("ratings")
            .document(ratingId)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {

                    addInfo(
                        card,
                        "⭐ Сіз бұл қатысушыны бағаладыңыз"
                    )

                } else {

                    addButton(card, "⭐ Бағалау") {
                        showRatingDialog(requestId, partnerUid)
                    }
                }
            }
            .addOnFailureListener { error ->

                addInfo(
                    card,
                    "Бағалау күйін тексеру мүмкін болмады"
                )

                Toast.makeText(
                    this,
                    error.localizedMessage,
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun showRatingDialog(
        requestId: String,
        partnerUid: String
    ) {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val description = TextView(this).apply {
            text = "Алмасу тәжірибесін бағалаңыз"
            textSize = 16f
            setTextColor(getColor(R.color.dagdy_navy))
        }

        val ratingBar = RatingBar(this).apply {
            numStars = 5
            stepSize = 1f
            rating = 0f
            setIsIndicator(false)
            max = 5
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val ratingText = TextView(this).apply {
            text = "0 / 5 жұлдыз"
            textSize = 14f
            setTextColor(getColor(R.color.dagdy_secondary))
            setPadding(0, 8, 0, 16)
        }

        ratingBar.setOnRatingBarChangeListener { _, rating, _ ->
            ratingText.text = "${rating.toInt()} / 5 жұлдыз"
        }

        val commentInput = EditText(this).apply {
            hint = "Пікіріңізді жазыңыз (міндетті емес)"
            minLines = 3
            maxLines = 5
            gravity = Gravity.TOP
            inputType =
                android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE

            filters = arrayOf(
                InputFilter.LengthFilter(500)
            )
        }

        layout.addView(description)
        layout.addView(ratingBar)
        layout.addView(ratingText)
        layout.addView(commentInput)

        val dialog = AlertDialog.Builder(this)
            .setTitle("⭐ Қатысушыны бағалау")
            .setView(layout)
            .setNegativeButton("Болдырмау", null)
            .setPositiveButton("Бағаны жіберу", null)
            .create()

        dialog.setOnShowListener {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {

                    val stars = ratingBar.rating.toInt()
                    val comment = commentInput.text.toString().trim()

                    if (stars !in 1..5) {
                        Toast.makeText(
                            this,
                            "1–5 жұлдыз аралығында баға таңдаңыз",
                            Toast.LENGTH_SHORT
                        ).show()

                        return@setOnClickListener
                    }

                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .isEnabled = false

                    saveRating(
                        requestId,
                        partnerUid,
                        stars,
                        comment,
                        dialog
                    )
                }
        }

        dialog.show()
    }

    private fun saveRating(
        requestId: String,
        partnerUid: String,
        stars: Int,
        comment: String,
        dialog: AlertDialog
    ) {

        if (stars !in 1..5) {
            Toast.makeText(
                this,
                "1 мен 5 жұлдыз аралығында баға беріңіз",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val uid = auth.currentUser?.uid ?: return

        val ratingId = "${requestId}_$uid"

        val requestRef = db.collection("requests")
            .document(requestId)

        val ratingRef = db.collection("ratings")
            .document(ratingId)

        db.runTransaction { transaction ->

            val request = transaction.get(requestRef)
            val existingRating = transaction.get(ratingRef)

            if (!request.exists()) {
                throw Exception("Алмасу табылмады")
            }

            if (request.getString("status") != "completed") {
                throw Exception("Тек аяқталған алмасуды бағалауға болады")
            }

            val fromUid = request.getString("fromUid") ?: ""
            val toUid = request.getString("toUid") ?: ""

            if (uid != fromUid && uid != toUid) {
                throw Exception("Бұл алмасуға қатыспайсыз")
            }

            val actualPartner =
                if (uid == fromUid) toUid else fromUid

            if (actualPartner != partnerUid) {
                throw Exception("Қатысушы мәліметтері сәйкес емес")
            }

            if (existingRating.exists()) {
                throw Exception("Сіз бұл қатысушыны бұрын бағаладыңыз")
            }

            val ratingData = hashMapOf<String, Any>(
                "requestId" to requestId,
                "reviewerUid" to uid,
                "reviewedUid" to partnerUid,
                "stars" to stars,
                "comment" to comment,
                "createdAt" to FieldValue.serverTimestamp()
            )

            transaction.set(ratingRef, ratingData)

        }.addOnSuccessListener {

            dialog.dismiss()

            Toast.makeText(
                this,
                "⭐ Бағаңыз сәтті жіберілді!",
                Toast.LENGTH_LONG
            ).show()

            loadRequests()

        }.addOnFailureListener { error ->

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .isEnabled = true

            Toast.makeText(
                this,
                "Бағаны сақтау қатесі: ${error.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Күй атауы
    private fun getStatusText(status: String): String {

        return when (status) {
            "pending" -> "Күтуде"
            "accepted" -> "Қабылданды"
            "rejected" -> "Қабылданбады"
            "completed" -> "Аяқталды"
            else -> status
        }
    }

    // Сабақ ұсынысын екінші қатысушыға көрсету
    private fun loadLessonForCard(
        card: LinearLayout,
        requestId: String,
        partnerUid: String
    ) {
        db.collection("lessons")
            .document(requestId)
            .get()
            .addOnSuccessListener { lesson ->

                if (!lesson.exists()) return@addOnSuccessListener

                val topic = lesson.getString("topic") ?: "Сабақ"
                val date = lesson.getString("date") ?: ""
                val time = lesson.getString("time") ?: ""
                val link = lesson.getString("meetingLink") ?: ""
                val status = lesson.getString("status") ?: "pending"
                val createdBy = lesson.getString("createdBy") ?: ""

                addInfo(card, "📚 Сабақ тақырыбы: $topic")
                addInfo(card, "📅 Күні: $date")
                addInfo(card, "🕒 Уақыты: $time")

                if (link.isNotBlank()) {
                    addInfo(card, "🔗 Кездесу сілтемесі: $link")
                }

                when (status) {

                    "pending" -> {
                        if (createdBy == auth.currentUser?.uid) {
                            addInfo(
                                card,
                                "Сабақ ұсынысыңыздың қабылдануын күтуде"
                            )
                        } else {
                            addButton(card, "✓ Сабақты қабылдау") {
                                updateLessonStatus(requestId, "confirmed")
                            }

                            addButton(card, "Бас тарту") {
                                updateLessonStatus(requestId, "rejected")
                            }
                        }
                    }

                    "confirmed" -> {
                        addInfo(card, "✓ Сабақ расталды!")

                        LessonReminderScheduler.schedule(
                            this,
                            requestId,
                            topic,
                            date,
                            time
                        )

                        addButton(card, "📅 Google Calendar-ға қосу") {
                            openGoogleCalendar(topic, date, time, link)
                        }
                    }

                    "rejected" -> {
                        addInfo(card, "Бұл сабақ ұсынысынан бас тартылды")
                    }
                }
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Сабақты жүктеу қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Сабақ ұсынысын қабылдау немесе бас тарту
    private fun updateLessonStatus(
        requestId: String,
        newStatus: String
    ) {
        val uid = auth.currentUser?.uid ?: return

        val lessonRef = db.collection("lessons")
            .document(requestId)

        lessonRef.get()
            .addOnSuccessListener { lesson ->

                if (!lesson.exists()) {
                    Toast.makeText(
                        this,
                        "Сабақ ұсынысы табылмады",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                val createdBy = lesson.getString("createdBy") ?: ""
                val members = lesson.get("members") as? List<*>

                if (uid == createdBy || members?.contains(uid) != true) {
                    Toast.makeText(
                        this,
                        "Бұл әрекетті орындауға рұқсат жоқ",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                if (lesson.getString("status") != "pending") {
                    Toast.makeText(
                        this,
                        "Бұл ұсыныс бұрын өңделген",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                lessonRef.update("status", newStatus)
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            if (newStatus == "confirmed")
                                "Сабақ ұсынысы қабылданды!"
                            else
                                "Сабақ ұсынысынан бас тартылды",
                            Toast.LENGTH_SHORT
                        ).show()

                        loadRequests()
                    }
                    .addOnFailureListener { error ->
                        Toast.makeText(
                            this,
                            "Өзгерту қатесі: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->
                Toast.makeText(
                    this,
                    "Сабақты тексеру қатесі: ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun openGoogleCalendar(
        topic: String,
        date: String,
        time: String,
        meetingLink: String
    ) {
        try {
            val datePatterns = listOf(
                "dd.MM.yyyy",
                "yyyy-MM-dd",
                "dd/MM/yyyy",
                "dd-MM-yyyy",
                "MM/dd/yyyy"
            )

            var parsedDate: java.util.Date? = null

            for (pattern in datePatterns) {
                try {
                    val formatter = SimpleDateFormat(
                        pattern,
                        Locale.getDefault()
                    ).apply {
                        isLenient = false
                    }

                    parsedDate = formatter.parse(date)
                    if (parsedDate != null) break

                } catch (_: Exception) {
                    // Келесі форматты тексеру
                }
            }

            if (parsedDate == null) {
                Toast.makeText(
                    this,
                    "Сабақ күнінің форматын тану мүмкін болмады: $date",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            val timePatterns = listOf(
                "HH:mm",
                "H:mm",
                "hh:mm a"
            )

            var parsedTime: java.util.Date? = null

            for (pattern in timePatterns) {
                try {
                    val formatter = SimpleDateFormat(
                        pattern,
                        Locale.getDefault()
                    ).apply {
                        isLenient = false
                    }

                    parsedTime = formatter.parse(time)
                    if (parsedTime != null) break

                } catch (_: Exception) {
                    // Келесі уақыт форматын тексеру
                }
            }

            if (parsedTime == null) {
                Toast.makeText(
                    this,
                    "Сабақ уақытының форматын тану мүмкін болмады: $time",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            val dateCalendar = Calendar.getInstance()
            val timeCalendar = Calendar.getInstance()

            dateCalendar.time = parsedDate
            timeCalendar.time = parsedTime

            val startCalendar = Calendar.getInstance().apply {
                set(
                    dateCalendar.get(Calendar.YEAR),
                    dateCalendar.get(Calendar.MONTH),
                    dateCalendar.get(Calendar.DAY_OF_MONTH),
                    timeCalendar.get(Calendar.HOUR_OF_DAY),
                    timeCalendar.get(Calendar.MINUTE),
                    0
                )
                set(Calendar.MILLISECOND, 0)
            }

            // Сабақ ұзақтығы — әдепкіде 60 минут
            val endCalendar = startCalendar.clone() as Calendar
            endCalendar.add(Calendar.HOUR_OF_DAY, 1)

            val description = buildString {
                append("DAGDY — Дағды алмасу сабағы\n")
                append("Тақырып: $topic")

                if (meetingLink.isNotBlank()) {
                    append("\n\nКездесу сілтемесі:\n")
                    append(meetingLink)
                }
            }

            val calendarIntent = Intent(
                Intent.ACTION_INSERT
            ).apply {
                data = CalendarContract.Events.CONTENT_URI

                putExtra(
                    CalendarContract.Events.TITLE,
                    "DAGDY: $topic"
                )

                putExtra(
                    CalendarContract.Events.DESCRIPTION,
                    description
                )

                putExtra(
                    CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                    startCalendar.timeInMillis
                )

                putExtra(
                    CalendarContract.EXTRA_EVENT_END_TIME,
                    endCalendar.timeInMillis
                )

                putExtra(
                    CalendarContract.Events.EVENT_LOCATION,
                    meetingLink
                )

                putExtra(
                    CalendarContract.Events.AVAILABILITY,
                    CalendarContract.Events.AVAILABILITY_BUSY
                )
            }

            // Алдымен Google Calendar ашуға тырысамыз
            val googleCalendarIntent = Intent(calendarIntent).apply {
                setPackage("com.google.android.calendar")
            }

            try {
                startActivity(googleCalendarIntent)

            } catch (_: ActivityNotFoundException) {

                // Google Calendar болмаса, басқа күнтізбе қолданбасын ұсынамыз
                try {
                    startActivity(
                        Intent.createChooser(
                            calendarIntent,
                            "Күнтізбе қолданбасын таңдаңыз"
                        )
                    )
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                        this,
                        "Телефонда күнтізбе қолданбасы табылмады",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

        } catch (error: Exception) {

            Toast.makeText(
                this,
                "Күнтізбеге қосу қатесі: ${error.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Хабарлама көрсету
    private fun showMessage(message: String) {

        container.removeAllViews()

        val text = TextView(this).apply {
            this.text = message
            textSize = 16f
            setPadding(16, 24, 16, 24)
            setTextColor(getColor(R.color.dagdy_secondary))
        }

        container.addView(text)
    }
}