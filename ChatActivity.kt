package com.example.dagdy

import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChatActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private lateinit var adapter: MessageAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var messageInput: EditText

    private lateinit var replyPreviewPanel: LinearLayout
    private lateinit var replyPreviewText: TextView

    private lateinit var uploadProgressPanel: LinearLayout
    private lateinit var uploadProgressText: TextView
    private lateinit var uploadProgress: ProgressBar

    private lateinit var filePickerLauncher:
            ActivityResultLauncher<Array<String>>

    private var messageListener: ListenerRegistration? = null

    private lateinit var chatId: String
    private lateinit var currentUid: String

    private var pendingReply: ChatMessage? = null

    // Аудио ойнатқыш
    private var mediaPlayer: MediaPlayer? = null
    private var currentAudioPath: String? = null
    private var audioDuration = 0
    private var audioPosition = 0
    private var audioIsPlaying = false

    private val audioHandler = Handler(Looper.getMainLooper())

    private val audioProgressRunnable = object : Runnable {
        override fun run() {
            val player = mediaPlayer

            if (player != null && audioIsPlaying) {
                try {
                    audioPosition = player.currentPosition

                    adapter.updateAudioState(
                        currentAudioPath,
                        audioIsPlaying,
                        audioPosition,
                        audioDuration
                    )

                    audioHandler.postDelayed(this, 500)

                } catch (_: Exception) {
                    stopAudio()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_chat)

        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        currentUid = auth.currentUser?.uid ?: run {
            finish()
            return
        }

        chatId = intent.getStringExtra("chatId") ?: ""

        if (chatId.isBlank()) {
            Toast.makeText(
                this,
                "Чат табылмады",
                Toast.LENGTH_SHORT
            ).show()

            finish()
            return
        }

        // Toolbar
        val toolbar = findViewById<MaterialToolbar>(
            R.id.chatToolbar
        )

        toolbar.title =
            intent.getStringExtra("partnerName") ?: "Чат"

        toolbar.setNavigationOnClickListener {
            finish()
        }

        // XML элементтері
        recyclerView = findViewById(R.id.rvMessages)
        messageInput = findViewById(R.id.etMessage)

        replyPreviewPanel =
            findViewById(R.id.replyPreviewPanel)

        replyPreviewText =
            findViewById(R.id.tvReplyPreview)

        uploadProgressPanel =
            findViewById(R.id.uploadProgressPanel)

        uploadProgressText =
            findViewById(R.id.uploadProgressText)

        uploadProgress =
            findViewById(R.id.uploadProgress)

        replyPreviewPanel.visibility = View.GONE
        uploadProgressPanel.visibility = View.GONE

        findViewById<View>(
            R.id.btnCancelReply
        ).setOnClickListener {
            cancelReply()
        }

        // MessageAdapter
        adapter = MessageAdapter(
            currentUid = currentUid,

            onFileClick = { file ->
                openChatFile(file)
            },

            onImageClick = { file ->
                openImage(file)
            },

            onVideoClick = { file ->
                openVideo(file)
            },

            onAudioClick = { file ->
                playAudio(file)
            },

            onAudioSeek = { file, position ->
                seekAudio(file, position)
            },

            onImageUrlRequest = { file, callback ->
                lifecycleScope.launch {
                    try {
                        callback(getSignedFileUrl(file))
                    } catch (e: Exception) {
                        android.util.Log.e(
                            "DAGDY_IMAGE",
                            "Суретті алу қатесі",
                            e
                        )
                        callback(null)
                    }
                }
            },

            onMessageLongClick = { message ->
                showMessageActions(message)
            }
        )

        recyclerView.layoutManager =
            LinearLayoutManager(this).apply {
                stackFromEnd = true
            }

        recyclerView.adapter = adapter

        // Файл таңдау
        filePickerLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                handleSelectedFile(uri)
            }
        }

        findViewById<MaterialButton>(
            R.id.btnSendMessage
        ).setOnClickListener {
            sendMessage()
        }

        findViewById<MaterialButton>(
            R.id.btnAttachFile
        ).setOnClickListener {
            openFilePicker()
        }

        messageInput.setOnEditorActionListener {
                _, actionId, _ ->

            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage()
                true
            } else {
                false
            }
        }

        listenMessages()
    }

    // =====================================
    // ФАЙЛ ТАҢДАУ
    // =====================================

    private fun openFilePicker() {
        filePickerLauncher.launch(
            arrayOf(
                "image/*",
                "video/*",
                "application/pdf",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "audio/*"
            )
        )
    }

    private fun handleSelectedFile(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Кейбір провайдерлер тұрақты рұқсат бермейді.
        }

        uploadSelectedFile(uri)
    }

    // =====================================
    // ФАЙЛ ЖҮКТЕУ
    // =====================================

    private fun uploadSelectedFile(uri: Uri) {

        lifecycleScope.launch {
            try {
                uploadProgressPanel.visibility = View.VISIBLE
                uploadProgress.progress = 0

                uploadProgressText.text =
                    "Файл жүктелуде... 0%"

                val uploaded = SupabaseFileUploader.upload(
                    context = this@ChatActivity,
                    uri = uri,
                    chatId = chatId
                ) { percent ->

                    uploadProgress.progress = percent

                    uploadProgressText.text =
                        "Файл жүктелуде... $percent%"
                }

                val data = hashMapOf<String, Any>(
                    "senderId" to currentUid,
                    "text" to "",
                    "filePath" to uploaded.path,
                    "fileName" to uploaded.fileName,
                    "mimeType" to uploaded.mimeType,
                    "fileSize" to uploaded.sizeBytes,
                    "createdAt" to FieldValue.serverTimestamp()
                )

                db.collection("chats")
                    .document(chatId)
                    .collection("messages")
                    .add(data)
                    .await()

                Toast.makeText(
                    this@ChatActivity,
                    "Файл сәтті жіберілді",
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {

                Toast.makeText(
                    this@ChatActivity,
                    "Файл жіберілмеді: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

                android.util.Log.e(
                    "DAGDY_FILE",
                    "Файл жіберу қатесі",
                    e
                )

            } finally {
                uploadProgressPanel.visibility = View.GONE
            }
        }
    }

    // =====================================
    // ХАБАРЛАМАЛАРДЫ ОҚУ
    // =====================================

    private fun listenMessages() {

        messageListener = db.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt")
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    Toast.makeText(
                        this,
                        "Хабарламаларды жүктеу мүмкін болмады",
                        Toast.LENGTH_SHORT
                    ).show()

                    android.util.Log.e(
                        "DAGDY_CHAT",
                        "Хабарламаларды оқу қатесі",
                        error
                    )

                    return@addSnapshotListener
                }

                val messages = snapshot?.documents?.map {
                        document ->

                    ChatMessage(
                        documentId = document.id,

                        senderUid =
                            document.getString("senderId") ?: "",

                        text =
                            document.getString("text") ?: "",

                        createdAt =
                            document.getTimestamp("createdAt"),

                        filePath =
                            document.getString("filePath"),

                        fileName =
                            document.getString("fileName"),

                        mimeType =
                            document.getString("mimeType"),

                        fileSize =
                            document.getLong("fileSize") ?: 0L,

                        replyToText =
                            document.getString("replyToText"),

                        replyToSenderUid =
                            document.getString("replyToSenderUid")
                    )

                } ?: emptyList()

                adapter.updateMessages(messages)

                if (messages.isNotEmpty()) {
                    recyclerView.scrollToPosition(
                        messages.size - 1
                    )
                }
            }
    }

    // =====================================
    // ХАБАРЛАМА ЖІБЕРУ
    // =====================================

    private fun sendMessage() {

        val text = messageInput.text.toString().trim()

        if (text.isEmpty()) return

        if (text.length > 2000) {
            messageInput.error =
                "2000 таңбадан аспауы керек"
            return
        }

        val reply = pendingReply

        val messageData = hashMapOf<String, Any>(
            "senderId" to currentUid,
            "text" to text,
            "createdAt" to FieldValue.serverTimestamp()
        )

        if (reply != null) {

            messageData["replyToText"] =
                reply.text.ifBlank {
                    reply.fileName ?: "Файл"
                }.take(150)

            messageData["replyToSenderUid"] =
                reply.senderUid
        }

        db.collection("chats")
            .document(chatId)
            .collection("messages")
            .add(messageData)
            .addOnSuccessListener {

                messageInput.text.clear()
                cancelReply()
            }
            .addOnFailureListener { error ->

                Toast.makeText(
                    this,
                    "Хабарлама жіберілмеді: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // =====================================
    // ХАБАРЛАМА ӘРЕКЕТТЕРІ
    // =====================================

    private fun showMessageActions(message: ChatMessage) {

        val isMine = message.senderUid == currentUid

        val actions = if (isMine) {
            arrayOf(
                "Көшіру",
                "Жауап беру",
                "Басқа чатқа жіберу",
                "Өңдеу",
                "Жою"
            )
        } else {
            arrayOf(
                "Көшіру",
                "Жауап беру",
                "Басқа чатқа жіберу"
            )
        }

        AlertDialog.Builder(this)
            .setTitle("Хабарлама әрекеттері")
            .setItems(actions) { _, which ->

                when (actions[which]) {
                    "Көшіру" ->
                        copyMessage(message)

                    "Жауап беру" ->
                        replyToMessage(message)

                    "Басқа чатқа жіберу" ->
                        forwardMessage(message)

                    "Өңдеу" ->
                        editMessage(message)

                    "Жою" ->
                        deleteMessage(message)
                }
            }
            .show()
    }

    // =====================================
    // КӨШІРУ
    // =====================================

    private fun copyMessage(message: ChatMessage) {

        val text = message.text.ifBlank {
            message.fileName ?: "Файл"
        }

        val clipboard =
            getSystemService(CLIPBOARD_SERVICE)
                    as ClipboardManager

        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                "DAGDY хабарламасы",
                text
            )
        )

        Toast.makeText(
            this,
            "Көшірілді",
            Toast.LENGTH_SHORT
        ).show()
    }

    // =====================================
    // ЖАУАП БЕРУ
    // =====================================

    private fun replyToMessage(message: ChatMessage) {

        pendingReply = message

        val replyText = message.text.ifBlank {
            message.fileName ?: "Файл"
        }

        replyPreviewText.text =
            "Жауап: ${replyText.take(100)}"

        replyPreviewPanel.visibility = View.VISIBLE

        messageInput.hint = "Жауабыңызды жазыңыз..."
        messageInput.requestFocus()
    }

    private fun cancelReply() {

        pendingReply = null

        replyPreviewPanel.visibility = View.GONE

        messageInput.hint = "Хабарлама..."
    }

    // =====================================
    // ХАБАРЛАМАНЫ ӨҢДЕУ
    // =====================================

    private fun editMessage(message: ChatMessage) {

        if (message.senderUid != currentUid) return

        if (message.documentId.isBlank()) return

        if (message.text.isBlank()) {
            Toast.makeText(
                this,
                "Бұл хабарламаны өңдеу мүмкін емес",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val editText = EditText(this).apply {
            setText(message.text)
            setSelection(text.length)
            hint = "Жаңа мәтін"
            setPadding(40, 25, 40, 25)
        }

        AlertDialog.Builder(this)
            .setTitle("Хабарламаны өңдеу")
            .setView(editText)
            .setNegativeButton("Болдырмау", null)
            .setPositiveButton("Сақтау") { _, _ ->

                val newText =
                    editText.text.toString().trim()

                if (newText.isEmpty() ||
                    newText.length > 2000
                ) {
                    Toast.makeText(
                        this,
                        "Мәтін 1–2000 таңба болуы керек",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setPositiveButton
                }

                db.collection("chats")
                    .document(chatId)
                    .collection("messages")
                    .document(message.documentId)
                    .update(
                        mapOf(
                            "text" to newText,
                            "edited" to true
                        )
                    )
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            "Хабарлама өңделді",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener { error ->

                        Toast.makeText(
                            this,
                            "Өңдеу мүмкін болмады: ${error.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .show()
    }

    // =====================================
    // ХАБАРЛАМАНЫ ЖОЮ
    // =====================================

    private fun deleteMessage(message: ChatMessage) {

        if (message.senderUid != currentUid) return

        if (message.documentId.isBlank()) return

        AlertDialog.Builder(this)
            .setTitle("Хабарламаны жою")
            .setMessage(
                "Бұл хабарламаны чаттан жойғыңыз келе ме?"
            )
            .setNegativeButton("Болдырмау", null)
            .setPositiveButton("Жою") { _, _ ->

                db.collection("chats")
                    .document(chatId)
                    .collection("messages")
                    .document(message.documentId)
                    .delete()
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            "Хабарлама жойылды",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener { error ->

                        Toast.makeText(
                            this,
                            "Жою мүмкін болмады: ${error.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .show()
    }

    // =====================================
    // БАСҚА ЧАТҚА ЖІБЕРУ
    // =====================================

    private fun forwardMessage(message: ChatMessage) {

        // Файл жолы бастапқы чатқа тиесілі.
        // Сондықтан басқа чатқа тек мәтін жіберіледі.

        if (message.text.isBlank()) {
            Toast.makeText(
                this,
                "Әзірге тек мәтіндік хабарламаларды жіберуге болады",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        lifecycleScope.launch {
            try {

                val snapshot = db.collection("chats")
                    .whereArrayContains("members", currentUid)
                    .get()
                    .await()

                val availableChats = snapshot.documents.filter {
                    it.id != chatId
                }

                if (availableChats.isEmpty()) {
                    Toast.makeText(
                        this@ChatActivity,
                        "Басқа чат табылмады",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@launch
                }

                val chatNames = availableChats.map { chat ->
                    chat.getString("partnerName")
                        ?: chat.getString("title")
                        ?: "Чат ${chat.id.take(8)}"
                }.toTypedArray()

                AlertDialog.Builder(this@ChatActivity)
                    .setTitle("Қай чатқа жібересіз?")
                    .setItems(chatNames) { _, index ->

                        val targetChat = availableChats[index]

                        val data = hashMapOf<String, Any>(
                            "senderId" to currentUid,
                            "text" to message.text,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "forwarded" to true
                        )

                        db.collection("chats")
                            .document(targetChat.id)
                            .collection("messages")
                            .add(data)
                            .addOnSuccessListener {

                                Toast.makeText(
                                    this@ChatActivity,
                                    "Хабарлама жіберілді",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .addOnFailureListener { error ->

                                Toast.makeText(
                                    this@ChatActivity,
                                    "Жіберу мүмкін болмады: ${error.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                    .setNegativeButton("Болдырмау", null)
                    .show()

            } catch (e: Exception) {

                Toast.makeText(
                    this@ChatActivity,
                    "Чаттарды алу қатесі: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // =====================================
    // SUPABASE ФАЙЛ СІЛТЕМЕСІ
    // =====================================

    private suspend fun getSignedFileUrl(
        file: ChatMessage
    ): String = withContext(Dispatchers.IO) {

        val path = file.filePath
            ?: throw Exception("Файл жолы табылмады")

        val user = FirebaseAuth.getInstance().currentUser
            ?: throw Exception("Аккаунтқа қайта кіріңіз")

        val token = user.getIdToken(true).await().token
            ?: throw Exception("Firebase токені алынбады")

        val endpoint =
            "https://ropaklflgrzeozrgkokj.supabase.co/functions/v1/dagdy-file-access"

        val connection =
            URL(endpoint).openConnection() as HttpURLConnection

        try {

            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            connection.doOutput = true

            connection.setRequestProperty(
                "apikey",
                BuildConfig.SUPABASE_PUBLISHABLE_KEY
            )

            connection.setRequestProperty(
                "Authorization",
                "Bearer $token"
            )

            connection.setRequestProperty(
                "X-DAGDY-Action",
                "download"
            )

            connection.setRequestProperty(
                "Content-Type",
                "application/json"
            )

            val body = JSONObject().apply {
                put("chatId", chatId)
                put("path", path)
            }

            connection.outputStream.use {
                it.write(
                    body.toString().toByteArray(Charsets.UTF_8)
                )
            }

            val status = connection.responseCode

            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: ""

            val json = JSONObject(response)

            if (status !in 200..299 ||
                !json.optBoolean("success")
            ) {
                throw Exception(
                    json.optString(
                        "error",
                        "Файл сілтемесін алу мүмкін болмады"
                    )
                )
            }

            json.getString("url")

        } finally {
            connection.disconnect()
        }
    }

    // =====================================
    // СУРЕТТІ ТОЛЫҚ ЭКРАНДА АШУ
    // =====================================

    private fun openImage(file: ChatMessage) {

        lifecycleScope.launch {
            try {

                val url = getSignedFileUrl(file)

                val dialog = Dialog(this@ChatActivity)

                dialog.requestWindowFeature(
                    Window.FEATURE_NO_TITLE
                )

                val imageView = ImageView(this@ChatActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setBackgroundColor(Color.BLACK)
                    contentDescription = "Сурет"
                }

                dialog.setContentView(imageView)
                dialog.show()

                dialog.window?.apply {
                    setBackgroundDrawableResource(
                        android.R.color.black
                    )

                    setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT
                    )
                }

                Glide.with(this@ChatActivity)
                    .load(url)
                    .fitCenter()
                    .into(imageView)

                imageView.setOnClickListener {
                    dialog.dismiss()
                }

            } catch (e: Exception) {

                Toast.makeText(
                    this@ChatActivity,
                    "Сурет ашылмады: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // =====================================
    // ВИДЕО ОЙНАТУ
    // =====================================

    private fun openVideo(file: ChatMessage) {

        lifecycleScope.launch {
            try {

                val url = getSignedFileUrl(file)

                val dialog = Dialog(this@ChatActivity)

                dialog.requestWindowFeature(
                    Window.FEATURE_NO_TITLE
                )

                val videoView = VideoView(this@ChatActivity)

                val container = FrameLayout(this@ChatActivity).apply {
                    setBackgroundColor(Color.BLACK)

                    addView(
                        videoView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            260.dp()
                        )
                    )
                }

                dialog.setContentView(container)
                dialog.show()

                dialog.window?.apply {
                    setBackgroundDrawableResource(
                        android.R.color.black
                    )

                    setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.WRAP_CONTENT
                    )
                }

                val controller = MediaController(this@ChatActivity)

                controller.setAnchorView(videoView)

                videoView.setMediaController(controller)
                videoView.setVideoURI(Uri.parse(url))

                videoView.setOnPreparedListener {
                    videoView.start()
                }

                dialog.setOnDismissListener {
                    videoView.stopPlayback()
                }

            } catch (e: Exception) {

                Toast.makeText(
                    this@ChatActivity,
                    "Видео ашылмады: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // =====================================
    // АУДИО ОЙНАТУ
    // =====================================

    private fun playAudio(file: ChatMessage) {

        val path = file.filePath ?: return

        if (currentAudioPath == path && mediaPlayer != null) {

            if (audioIsPlaying) {

                mediaPlayer?.pause()
                audioIsPlaying = false

                audioHandler.removeCallbacks(
                    audioProgressRunnable
                )

            } else {

                mediaPlayer?.start()
                audioIsPlaying = true

                audioHandler.post(
                    audioProgressRunnable
                )
            }

            adapter.updateAudioState(
                currentAudioPath,
                audioIsPlaying,
                audioPosition,
                audioDuration
            )

            return
        }

        stopAudio()

        lifecycleScope.launch {
            try {

                val url = getSignedFileUrl(file)

                currentAudioPath = path
                audioPosition = 0
                audioDuration = 0
                audioIsPlaying = false

                val player = MediaPlayer()

                mediaPlayer = player

                player.setDataSource(url)

                player.setOnPreparedListener { preparedPlayer ->

                    audioDuration = preparedPlayer.duration

                    preparedPlayer.start()

                    audioIsPlaying = true

                    adapter.updateAudioState(
                        currentAudioPath,
                        true,
                        0,
                        audioDuration
                    )

                    audioHandler.post(
                        audioProgressRunnable
                    )
                }

                player.setOnCompletionListener {

                    audioIsPlaying = false
                    audioPosition = 0

                    adapter.updateAudioState(
                        currentAudioPath,
                        false,
                        0,
                        audioDuration
                    )

                    audioHandler.removeCallbacks(
                        audioProgressRunnable
                    )
                }

                player.setOnErrorListener { _, _, _ ->

                    stopAudio()

                    Toast.makeText(
                        this@ChatActivity,
                        "Аудионы ойнату мүмкін болмады",
                        Toast.LENGTH_SHORT
                    ).show()

                    true
                }

                player.prepareAsync()

            } catch (e: Exception) {

                stopAudio()

                Toast.makeText(
                    this@ChatActivity,
                    "Аудио ашылмады: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun seekAudio(
        file: ChatMessage,
        position: Int
    ) {

        if (file.filePath != currentAudioPath) return

        try {
            mediaPlayer?.seekTo(position)
            audioPosition = position
        } catch (_: Exception) {
        }
    }

    private fun stopAudio() {

        audioHandler.removeCallbacks(
            audioProgressRunnable
        )

        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }

        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }

        mediaPlayer = null
        currentAudioPath = null
        audioPosition = 0
        audioDuration = 0
        audioIsPlaying = false

        if (::adapter.isInitialized) {
            adapter.updateAudioState(
                null,
                false,
                0,
                0
            )
        }
    }

    // =====================================
    // ФАЙЛ АШУ
    // =====================================

    private fun openChatFile(file: ChatMessage) {

        lifecycleScope.launch {
            try {

                val signedUrl = getSignedFileUrl(file)

                val openIntent = Intent(
                    Intent.ACTION_VIEW
                ).apply {

                    setDataAndType(
                        Uri.parse(signedUrl),
                        file.mimeType ?: "*/*"
                    )

                    addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                startActivity(
                    Intent.createChooser(
                        openIntent,
                        "Файлды ашу"
                    )
                )

            } catch (e: Exception) {

                Toast.makeText(
                    this@ChatActivity,
                    "Файл ашылмады: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // =====================================
    // DP
    // =====================================

    private fun Int.dp(): Int {
        return (
                this * resources.displayMetrics.density
                ).toInt()
    }

    // =====================================
    // ACTIVITY ЖАБЫЛУЫ
    // =====================================

    override fun onDestroy() {

        messageListener?.remove()

        stopAudio()

        super.onDestroy()
    }
}