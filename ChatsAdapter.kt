package com.example.dagdy

import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

data class ChatItem(
    val chatId: String = "",
    val partnerUid: String = "",
    val partnerName: String = "",
    val skill: String = "",
    val lastMessage: String = "",
    val time: String = "",
    val sortTime: Long = 0L,
    val photoBase64: String? = null
)

class ChatsAdapter(
    private val onChatClick: (ChatItem) -> Unit,
    private val onChatLongClick: (ChatItem) -> Unit
) : RecyclerView.Adapter<ChatsAdapter.ChatViewHolder>() {

    private val chats = mutableListOf<ChatItem>()

    class ChatViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {

        val avatar: ImageView =
            view.findViewById(R.id.ivChatAvatar)

        val name: TextView =
            view.findViewById(R.id.tvChatName)

        val skill: TextView =
            view.findViewById(R.id.tvChatSkill)

        val message: TextView =
            view.findViewById(R.id.tvLastMessage)

        val time: TextView =
            view.findViewById(R.id.tvChatTime)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ChatViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat, parent, false)

        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ChatViewHolder,
        position: Int
    ) {

        val item = chats[position]

        holder.name.text = item.partnerName
        holder.skill.text = "🎯 ${item.skill}"
        holder.message.text = item.lastMessage
        holder.time.text = item.time

        if (!item.photoBase64.isNullOrEmpty()) {

            try {

                val bytes = Base64.decode(
                    item.photoBase64,
                    Base64.DEFAULT
                )

                Glide.with(holder.itemView.context)
                    .load(bytes)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(holder.avatar)

            } catch (_: Exception) {

                holder.avatar.setImageResource(
                    R.drawable.ic_person
                )
            }

        } else {

            holder.avatar.setImageResource(
                R.drawable.ic_person
            )
        }

        // Чатты ашу
        holder.itemView.setOnClickListener {
            onChatClick(item)
        }

        // Ұзақ басу арқылы өшіру мәзірін ашу
        holder.itemView.setOnLongClickListener {

            onChatLongClick(item)
            true
        }
    }

    override fun getItemCount(): Int = chats.size

    fun updateChats(newChats: List<ChatItem>) {

        chats.clear()
        chats.addAll(newChats)

        notifyDataSetChanged()
    }
}