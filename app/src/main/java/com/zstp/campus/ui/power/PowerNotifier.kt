package com.zstp.campus.ui.power

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.zstp.campus.R
import java.util.Locale

object PowerNotifier {
    private const val CHANNEL_ID = "power_low"
    private const val NOTIFICATION_ID = 1001

    fun notifyLow(context: Context, kwh: Double) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "电费低余额提醒",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_power)
            .setContentTitle("宿舍电费余额偏低")
            .setContentText(String.format(Locale.US, "当前剩余 %.2f 度，记得及时充值。", kwh))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}
