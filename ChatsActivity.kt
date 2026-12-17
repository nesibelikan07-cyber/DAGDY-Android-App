package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatsActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var recyclerChats: RecyclerView
    private lateinit var tvEmptyChats: TextView
    private lateinit var chatsAdapter: ChatsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_chats)

        onBackPressedDispatcher.addCallback(this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goToHome()
                }
            }
        )

        recyclerChats = findViewById(R.id.recyclerChats)
        tvEmptyChats = findViewById(R.id.tvEmptyChats)

        val toolbar = findViewById<MaterialToolbar>(
            R.id.toolbarChats
        )

        val bottomNavigation = findViewById<BottomNavigationView>(
            R.id.bottomNavigation
        )

        toolbar.setNavigationOnClickListener {
            goToHome()
        }

        // Чат адаптері
        chatsAdapter = ChatsAdapter(

            onChatClick = { chat ->

                val intent = Intent(
                    this,
                    ChatActivity::class.java
                )

                intent.putExtra("chatId", chat.chatId)
                intent.putExtra("partnerName", chat.partnerName)
                intent.putExtra("partnerUid", chat.partnerUid)

                startActivity(intent)
            },

            onChatLongClick = { chat ->
                showDeleteOptions(chat)
            }
        )

        recyclerChats.layoutManager =
            LinearLayoutManager(this)

        recyclerChats.adapter = chatsAdapter

        // Төменгі навигация
        bottomNavigation.selectedItemId = R.id.navChats

        bottomNavigation.setOnItemSelectedListener { item ->

            when (item.itemId) {

                R.id.navHome -> {
                    startActivity(
                        Intent(this, HomeActivity::class.java)
                    )
                    finish()
                    true
                }

                R.id.navSkills -> {
                    startActivity(
                        Intent(this, SkillsActivity::class.java)
                    )
                    finish()
                    true
                }

                R.id.navChats -> true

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

        loadChats()
    }
    private fun goToHome() {
        val intent = Intent(this, HomeActivity::class.java)

        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP

        startActivity(intent)
        finish()
    }

    // Ұзақ басқанда өшіру мәзірі
    private fun showDeleteOptions(chat: ChatItem) {

        val options = arrayOf(
            "Тек мен үшін өшіру",
            "Барлығы үшін өшіру",
            "Болдырмау"
        )

        AlertDialog.Builder(this)
            .setTitle("«${chat.partnerName}» чаты")
            .setItems(options) { dialog, which ->

                when (which) {

                    0 -> confirmDeleteForMe(chat)

                    1 -> confirmDeleteForEveryone(chat)

                    2 -> dialog.dismiss()
                }
            }
            .show()
    }

    // Тек өз аккаунтымнан өшіру
    private fun confirmDeleteForMe(chat: ChatItem) {

        AlertDialog.Builder(this)
            .setTitle("Чатты өшіру")
            .setMessage(
                "Бұл чат сенің тізіміңнен өшіріледі. " +
                        "Екінші пайдаланушыда сақталады. Жалғастырасыз ба?"
            )
            .setNegativeButton("Болдырмау", null)
            .setPositiveButton("Өшіру") { _, _ ->

                val uid = auth.currentUser?.uid ?: return@setPositiveButton

                db.collection("chats")
                    .document(chat.chatId)
                    .update(
                        "deletedFor",
                        FieldValue.arrayUnion(uid)
                    )
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            "Чат сенің тізіміңнен өшірілді",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener {

                        Toast.makeText(
                            this,
                            "Чатты өшіру мүмкін болмады",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
            .show()
    }

    // Екі пайдаланушыдан да өшіру
    private fun confirmDeleteForEveryone(chat: ChatItem) {

        AlertDialog.Builder(this)
            .setTitle("Барлығы үшін өшіру")
            .setMessage(
                "Чат екі пайдаланушының тізімінен де жасырылады. " +
                        "Бұл әрекетті орындағыңыз келе ме?"
            )
            .setNegativeButton("Болдырмау", null)
            .setPositiveButton("Барлығы үшін өшіру") { _, _ ->

                db.collection("chats")
                    .document(chat.chatId)
                    .update(
                        mapOf(
                            "deletedForAll" to true,
                            "deletedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            "Чат екі жақтан да өшірілді",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener {

                        Toast.makeText(
                            this,
                            "Чатты өшіру мүмкін болмады",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
            .show()
    }

    // Чаттарды жүктеу
    private fun loadChats() {

        val currentUid = auth.currentUser?.uid

        if (currentUid == null) {
            showEmpty("Алдымен аккаунтқа кіріңіз")
            return
        }

        db.collection("chats")
            .whereArrayContains("members", currentUid)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    showEmpty("Чаттарды жүктеу мүмкін болмады")
                    return@addSnapshotListener
                }

                if (snapshot == null || snapshot.isEmpty) {
                    chatsAdapter.updateChats(emptyList())
                    showEmpty("Әзірге чаттарыңыз жоқ")
                    return@addSnapshotListener
                }

                // Өшірілген чаттарды көрсетпеу
                val visibleDocuments = snapshot.documents.filter { document ->

                    val deletedForAll =
                        document.getBoolean("deletedForAll") ?: false

                    val deletedFor =
                        document.get("deletedFor") as? List<*>
                            ?: emptyList<Any>()

                    !deletedForAll && !deletedFor.contains(currentUid)
                }

                if (visibleDocuments.isEmpty()) {
                    chatsAdapter.updateChats(emptyList())
                    showEmpty("Әзірге чаттарыңыз жоқ")
                    return@addSnapshotListener
                }

                val chatInfoList =
                    visibleDocuments.mapNotNull { document ->

                        val fromUid =
                            document.getString("fromUid") ?: ""

                        val toUid =
                            document.getString("toUid") ?: ""

                        val partnerUid = when (currentUid) {
                            fromUid -> toUid
                            toUid -> fromUid
                            else -> ""
                        }

                        if (partnerUid.isEmpty()) {
                            null
                        } else {

                            val partnerName =
                                if (currentUid == fromUid) {
                                    document.getString("toName")
                                } else {
                                    document.getString("fromName")
                                } ?: "Қолданушы"

                            Triple(
                                document,
                                partnerUid,
                                partnerName
                            )
                        }
                    }

                if (chatInfoList.isEmpty()) {
                    chatsAdapter.updateChats(emptyList())
                    showEmpty("Әзірге чаттарыңыз жоқ")
                    return@addSnapshotListener
                }

                val loadedChats = mutableListOf<ChatItem>()
                var completedRequests = 0

                chatInfoList.forEach { (document, partnerUid, partnerName) ->

                    db.collection("publicUsers")
                        .document(partnerUid)
                        .get()
                        .addOnCompleteListener { task ->

                            val photoBase64 =
                                if (task.isSuccessful) {
                                    task.result?.getString("photoBase64")
                                } else {
                                    null
                                }

                            val lastMessage =
                                document.getString("lastMessage")
                                    ?: "Чатты ашу үшін басыңыз"

                            val lastMessageAt =
                                getMessageTime(
                                    document.get("lastMessageAt")
                                )

                            val chat = ChatItem(
                                chatId = document.id,
                                partnerUid = partnerUid,
                                partnerName = partnerName,
                                skill = document.getString("skill") ?: "",
                                lastMessage = lastMessage,
                                time = formatTime(lastMessageAt),
                                sortTime = lastMessageAt?.time ?: 0L,
                                photoBase64 = photoBase64
                            )

                            loadedChats.add(chat)
                            completedRequests++

                            if (completedRequests == chatInfoList.size) {

                                val sortedChats =
                                    loadedChats.sortedByDescending {
                                        it.sortTime
                                    }

                                chatsAdapter.updateChats(sortedChats)

                                if (sortedChats.isEmpty()) {
                                    showEmpty("Әзірге чаттарыңыз жоқ")
                                } else {
                                    tvEmptyChats.visibility = View.GONE
                                    recyclerChats.visibility = View.VISIBLE
                                }
                            }
                        }
                }
            }
    }

    private fun getMessageTime(value: Any?): Date? {

        return when (value) {
            is Timestamp -> value.toDate()
            is Date -> value
            is Long -> Date(value)
            else -> null
        }
    }

    private fun formatTime(date: Date?): String {

        if (date == null) return ""

        val now = Date()

        val currentDay = SimpleDateFormat(
            "yyyyMMdd",
            Locale.getDefault()
        ).format(now)

        val messageDay = SimpleDateFormat(
            "yyyyMMdd",
            Locale.getDefault()
        ).format(date)

        return if (currentDay == messageDay) {

            SimpleDateFormat(
                "HH:mm",
                Locale.getDefault()
            ).format(date)

        } else {

            SimpleDateFormat(
                "dd.MM",
                Locale.getDefault()
            ).format(date)
        }
    }

    private fun showEmpty(message: String) {

        tvEmptyChats.text = message
        tvEmptyChats.visibility = View.VISIBLE
        recyclerChats.visibility = View.GONE
    }
}