package com.example.chat.transfer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Кнопки «Принять» и «Отклонить» в уведомлении о входящей передаче. */
class TransferActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESPOND) return
        val token = intent.getStringExtra(EXTRA_TOKEN) ?: return
        val accept = intent.getBooleanExtra(EXTRA_ACCEPT, false)
        TransferManager.respondToRequest(token, accept)
    }

    companion object {
        const val ACTION_RESPOND = "com.example.chat.transfer.ACTION_RESPOND"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_ACCEPT = "accept"
    }
}
