package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import kotlin.random.Random

class ComplimentNotificationWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    if (Build.VERSION.SDK_INT >= 33 &&
      ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return Result.success()
    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(
        NotificationChannel(CHANNEL_ID, "Superstar reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
          description = "Gentle, encouraging reminders from Lilo Studio"
        },
      )
    }
    val message = MESSAGES.random()
    val intent = Intent(applicationContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      applicationContext, 1001, intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification_star)
      .setContentTitle("A reminder for your star power ✨")
      .setContentText(message)
      .setStyle(NotificationCompat.BigTextStyle().bigText(message))
      .setContentIntent(pendingIntent)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .build()
    NotificationManagerCompat.from(applicationContext).notify(Random.nextInt(10000, 99999), notification)
    return Result.success()
  }

  companion object {
    const val CHANNEL_ID = "lilo_superstar_reminders"
    val MESSAGES = listOf(
      "I love you. Keep shining.",
      "Your fans love your voice.",
      "The guys love your voice — keep singing.",
      "You are a star. Never forget it.",
      "You are so sexy — own the stage.",
      "You are the prettiest, inside and out.",
      "Your voice makes every song special.",
      "The stage was made for you.",
      "Your talent is unforgettable.",
      "You make people smile when you sing.",
      "Keep going, superstar. You're amazing.",
      "Your energy lights up the room.",
      "Someone is lucky to hear you sing.",
      "You were born to shine.",
      "Your confidence is beautiful.",
      "The world needs more of your music.",
      "You are loved more than you know.",
      "Take a breath. You're doing brilliantly.",
      "Your next performance will be magical.",
    )
  }
}
