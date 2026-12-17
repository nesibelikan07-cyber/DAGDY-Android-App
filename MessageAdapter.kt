package com.example.dagdy

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

data class ChatMessage(
    val documentId: String = "",
    val senderUid: String = "",
    val text: String = "",
    val createdAt: Timestamp? = null,
    val filePath: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long = 0L,
    val replyToText: String? = null,
    val replyToSenderUid: String? = null
)

class MessageAdapter(
    private val currentUid: String,
    private val onFileClick: (ChatMessage) -> Unit,
    private val onImageClick: (ChatMessage) -> Unit,
    private val onVideoClick: (ChatMessage) -> Unit,
    private val onAudioClick: (ChatMessage) -> Unit,
    private val onAudioSeek: (ChatMessage, Int) -> Unit,
    private val onImageUrlRequest: (ChatMessage, (String?) -> Unit) -> Unit,
    private val onMessageLongClick: (ChatMessage) -> Unit
) : RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

    private val messages = mutableListOf<ChatMessage>()

    private var playingPath: String? = null
    private var audioPlaying = false
    private var audioPosition = 0
    private var audioDuration = 0

    class MessageViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {

        val message: TextView = view.findViewById(R.id.tvMessage)
        val time: TextView = view.findViewById(R.id.tvMessageTime)

        val fileCard: LinearLayout = view.findViewById(R.id.fileCard)
        val fileIcon: TextView = view.findViewById(R.id.tvFileIcon)
        val fileName: TextView = view.findViewById(R.id.tvFileName)
        val fileSize: TextView = view.findViewById(R.id.tvFileSize)

        val imagePreview: ImageView =
            view.findViewById(R.id.ivFilePreview)

        val videoPreview: FrameLayout =
            view.findViewById(R.id.videoPreview)

        val videoPlay: TextView =
            view.findViewById(R.id.tvVideoPlay)

        val audioControls: LinearLayout =
            view.findViewById(R.id.audioControls)

        val audioPlay: TextView =
            view.findViewById(R.id.tvAudioPlay)

        val audioSeek: SeekBar =
            view.findViewById(R.id.audioSeek)

        val audioTime: TextView =
            view.findViewById(R.id.tvAudioTime)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_message, parent, false)

        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: MessageViewHolder,
        position: Int
    ) {
        val item = messages[position]
        val isMine = item.senderUid == currentUid
        val hasFile = !item.filePath.isNullOrBlank()
        val mime = item.mimeType ?: ""

        val isImage = hasFile && mime.startsWith("image/")
        val isVideo = hasFile && mime.startsWith("video/")
        val isAudio = hasFile && mime.startsWith("audio/")

        // Хабарламаға ұзақ басқанда әрекеттер мәзірі ашылады
        holder.itemView.setOnLongClickListener {
            onMessageLongClick(item)
            true
        }

        val displayText = buildString {
            if (!item.replyToText.isNullOrBlank()) {
                append("↪ ")
                append(item.replyToText)
                append("\n\n")
            }
            append(item.text)
        }

        holder.message.text = displayText
        holder.message.visibility =
            if (displayText.isBlank()) View.GONE else View.VISIBLE

        val messageParams =
            holder.message.layoutParams as LinearLayout.LayoutParams

        messageParams.gravity =
            if (isMine) Gravity.END else Gravity.START

        messageParams.marginStart = if (isMine) 45 else 0
        messageParams.marginEnd = if (isMine) 0 else 45

        holder.message.layoutParams = messageParams

        holder.message.background = GradientDrawable().apply {
            setColor(
                if (isMine) Color.rgb(118, 87, 232)
                else Color.WHITE
            )
            cornerRadius = 22f
        }

        holder.message.setTextColor(
            if (isMine) Color.WHITE else Color.rgb(32, 35, 58)
        )

        holder.fileCard.visibility =
            if (hasFile) View.VISIBLE else View.GONE

        val fileParams =
            holder.fileCard.layoutParams as LinearLayout.LayoutParams

        fileParams.gravity =
            if (isMine) Gravity.END else Gravity.START

        fileParams.marginStart = if (isMine) 45 else 0
        fileParams.marginEnd = if (isMine) 0 else 45

        holder.fileCard.layoutParams = fileParams

        // Қайта қолданылатын View-дағы ескі әрекеттерді тазалау
        holder.fileCard.setOnClickListener(null)
        holder.imagePreview.setOnClickListener(null)
        holder.videoPreview.setOnClickListener(null)
        holder.videoPlay.setOnClickListener(null)
        holder.audioPlay.setOnClickListener(null)

        Glide.with(holder.imagePreview).clear(holder.imagePreview)
        holder.imagePreview.setImageDrawable(null)
        holder.imagePreview.tag = null

        holder.imagePreview.visibility = View.GONE
        holder.videoPreview.visibility = View.GONE
        holder.audioControls.visibility = View.GONE
        holder.fileIcon.visibility = View.GONE

        if (hasFile) {
            holder.fileName.text = item.fileName ?: "Файл"

            holder.fileSize.text =
                if (item.fileSize > 0) {
                    String.format(
                        Locale.getDefault(),
                        "%.2f MB",
                        item.fileSize / (1024.0 * 1024.0)
                    )
                } else {
                    "Файлды ашу үшін басыңыз"
                }

            when {
                isImage -> {
                    holder.imagePreview.visibility = View.VISIBLE
                    holder.imagePreview.tag = item.filePath

                    holder.imagePreview.setOnClickListener {
                        onImageClick(item)
                    }

                    onImageUrlRequest(item) { imageUrl ->
                        if (holder.imagePreview.tag != item.filePath) {
                            return@onImageUrlRequest
                        }

                        if (!imageUrl.isNullOrBlank()) {
                            Glide.with(holder.imagePreview)
                                .load(imageUrl)
                                .centerCrop()
                                .into(holder.imagePreview)
                        } else {
                            holder.imagePreview.visibility = View.GONE
                        }
                    }
                }

                isVideo -> {
                    holder.videoPreview.visibility = View.VISIBLE

                    holder.videoPreview.setOnClickListener {
                        onVideoClick(item)
                    }

                    holder.videoPlay.setOnClickListener {
                        onVideoClick(item)
                    }
                }

                isAudio -> {
                    holder.audioControls.visibility = View.VISIBLE

                    val isCurrent = item.filePath == playingPath

                    holder.audioPlay.text =
                        if (isCurrent && audioPlaying) "Ⅱ" else "▶️"

                    holder.audioSeek.max =
                        if (isCurrent && audioDuration > 0) {
                            audioDuration
                        } else {
                            100
                        }

                    holder.audioSeek.progress =
                        if (isCurrent) audioPosition else 0

                    holder.audioTime.text =
                        if (isCurrent && audioDuration > 0) {
                            "${formatTime(audioPosition)} / ${formatTime(audioDuration)}"
                        } else {
                            "Аудионы ойнату үшін басыңыз"
                        }

                    holder.audioPlay.setOnClickListener {
                        onAudioClick(item)
                    }

                    holder.audioSeek.setOnSeekBarChangeListener(
                        object : SeekBar.OnSeekBarChangeListener {

                            override fun onProgressChanged(
                                seekBar: SeekBar?,
                                progress: Int,
                                fromUser: Boolean
                            ) {}

                            override fun onStartTrackingTouch(
                                seekBar: SeekBar?
                            ) {}

                            override fun onStopTrackingTouch(
                                seekBar: SeekBar?
                            ) {
                                seekBar?.let {
                                    onAudioSeek(item, it.progress)
                                }
                            }
                        }
                    )
                }

                else -> {
                    holder.fileIcon.visibility = View.VISIBLE

                    holder.fileIcon.text = when {
                        mime == "application/pdf" -> "📕"
                        mime.contains("word") -> "📘"
                        else -> "📄"
                    }

                    holder.fileCard.setOnClickListener {
                        onFileClick(item)
                    }
                }
            }
        }

        val timeParams =
            holder.time.layoutParams as LinearLayout.LayoutParams

        timeParams.gravity =
            if (isMine) Gravity.END else Gravity.START

        holder.time.layoutParams = timeParams

        holder.time.text = item.createdAt?.toDate()?.let {
            SimpleDateFormat(
                "HH:mm",
                Locale.getDefault()
            ).format(it)
        } ?: ""
    }

    private fun formatTime(milliseconds: Int): String {
        val totalSeconds = milliseconds / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60

        return String.format(
            Locale.getDefault(),
            "%d:%02d",
            minutes,
            seconds
        )
    }

    fun updateAudioState(
        path: String?,
        isPlaying: Boolean,
        position: Int,
        duration: Int
    ) {
        playingPath = path
        audioPlaying = isPlaying
        audioPosition = position
        audioDuration = duration
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = messages.size

    fun updateMessages(newMessages: List<ChatMessage>) {
        messages.clear()
        messages.addAll(newMessages)
        notifyDataSetChanged()
    }
}