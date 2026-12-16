package com.example.wechatautobook.service

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.wechatautobook.data.BillDatabaseHelper
import com.example.wechatautobook.parser.WeChatBillParser

class WeChatNotificationListenerService : NotificationListenerService() {

    companion object {
        const val WECHAT_PACKAGE = "com.tencent.mm"
        const val ACTION_BILL_ADDED = "com.example.wechatautobook.ACTION_BILL_ADDED"
    }

    private lateinit var dbHelper: BillDatabaseHelper

    override fun onCreate() {
        super.onCreate()
        dbHelper = BillDatabaseHelper(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != WECHAT_PACKAGE) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getString(Notification.EXTRA_TITLE)
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        val parsed = WeChatBillParser.parseNotification(title, text) ?: return

        // 防止微信通知更新导致 10 秒内重复记账
        if (dbHelper.isDuplicateRecent(parsed.amount, parsed.merchant, parsed.timestamp)) {
            return
        }

        dbHelper.insertBill(parsed)

        // 通知主界面刷新
        sendBroadcast(Intent(ACTION_BILL_ADDED).setPackage(packageName))
    }
}
