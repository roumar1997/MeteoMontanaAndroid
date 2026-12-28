package com.meteomontana.android.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.meteomontana.android.R

/**
 * El canal de avisos de Cumbre. Con la app cerrada el aviso lo pinta Firebase y solo usa este canal si ya
 * existe: por eso se crea al arrancar y no al recibir el primero (si no, caen en el genérico y no asoman).
 */
object PushChannel {
    /** El mismo nombre que manda el servidor en cada aviso (`FcmService`) y que lleva el manifiesto. */
    const val ID = "meteomontana_general"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(ID, context.getString(R.string.push_channel_name), NotificationManager.IMPORTANCE_HIGH)
        channel.description = context.getString(R.string.push_channel_description)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }
}
