package com.example.dagdy

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object LessonReminderScheduler {

    fun schedule(
        context: Context,
        requestId: String,
        topic: String,
        date: String,
        time: String
    ) {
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
                parsedDate = SimpleDateFormat(
                    pattern,
                    Locale.getDefault()
                ).apply {
                    isLenient = false
                }.parse(date)

                if (parsedDate != null) break
            } catch (_: Exception) {
            }
        }

        if (parsedDate == null) return

        var parsedTime: java.util.Date? = null

        for (pattern in listOf("HH:mm", "H:mm", "hh:mm a")) {
            try {
                parsedTime = SimpleDateFormat(
                    pattern,
                    Locale.getDefault()
                ).apply {
                    isLenient = false
                }.parse(time)

                if (parsedTime != null) break
            } catch (_: Exception) {
            }
        }

        if (parsedTime == null) return

        val day = Calendar.getInstance().apply {
            this.time = parsedDate
        }

        val clock = Calendar.getInstance().apply {
            this.time = parsedTime
        }

        val lessonTime = Calendar.getInstance().apply {
            set(
                day.get(Calendar.YEAR),
                day.get(Calendar.MONTH),
                day.get(Calendar.DAY_OF_MONTH),
                clock.get(Calendar.HOUR_OF_DAY),
                clock.get(Calendar.MINUTE),
                0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        scheduleOne(
            context,
            requestId,
            1,
            lessonTime - 24L * 60L * 60L * 1000L,
            topic,
            "Ертең сіздің DAGDY сабағыңыз бар!"
        )

        scheduleOne(
            context,
            requestId,
            2,
            lessonTime - 60L * 60L * 1000L,
            topic,
            "Сабағыңыз бір сағаттан кейін басталады!"
        )
    }

    private fun scheduleOne(
        context: Context,
        requestId: String,
        reminderType: Int,
        triggerAt: Long,
        topic: String,
        message: String
    ) {
        if (triggerAt <= System.currentTimeMillis()) return

        val notificationId =
            (requestId + reminderType).hashCode() and 0x7fffffff

        val intent = Intent(
            context,
            LessonReminderReceiver::class.java
        ).apply {
            putExtra("title", "DAGDY: $topic")
            putExtra("message", message)
            putExtra("notificationId", notificationId)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE)
                    as AlarmManager

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent
        )
    }
}