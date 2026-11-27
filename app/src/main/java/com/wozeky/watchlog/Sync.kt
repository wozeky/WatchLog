package com.wozeky.watchlog

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.*
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.*
import java.util.concurrent.TimeUnit

object Sync {
    const val PREFIX = "/watchlog/v1/"
    fun isWatch(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)
    fun kick(c: Context) {
        val wm = WorkManager.getInstance(c)
        // Queue per change; APPEND_OR_REPLACE prevents a lost wake-up during an active worker.
        wm.enqueueUniqueWork("outbox", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<OutboxWorker>().setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
        reminder(c)
        Catalog.schedule(c)
    }
    fun reminder(c: Context) {
        if (isWatch(c)) return
        WorkManager.getInstance(c).enqueueUniqueWork("online-reminder",ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    fun init(c: Context) {
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("reconcile",ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<OutboxWorker>(15,TimeUnit.MINUTES).build())
        kick(c)
    }
    fun accept(c: Context, item: DataItem): Boolean {
        val path = item.uri.path ?: return false
        if (!path.startsWith(PREFIX)) return false
        val e = runCatching { DataMapItem.fromDataItem(item).dataMap.getString("record")?.let { Entry.parse(it) } }.getOrNull() ?: return false
        if (path != PREFIX+e.id) return false
        return Store.of(c).merge(e)
    }
    fun changed(c: Context) {
        c.sendBroadcast(Intent("com.wozeky.watchlog.REFRESH").setPackage(c.packageName))
        reminder(c)
        Catalog.schedule(c)
    }
}
class WatchDataService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        var changed = false
        for (event in events) if (event.type == DataEvent.TYPE_CHANGED && Sync.accept(this,event.dataItem)) changed = true
        if(changed) Sync.changed(this)
    }
}
class OutboxWorker(context: Context, params: WorkerParameters) : Worker(context,params) {
    override fun doWork(): Result {
        val c = applicationContext
        val store = Store.of(c)
        try {
            val client = Wearable.getDataClient(c)
            val buffer = Tasks.await(client.dataItems,20,TimeUnit.SECONDS)
            var changed = false
            try { for (item in buffer) if (Sync.accept(c,item)) changed = true } finally { buffer.release() }
            if (changed) Sync.changed(c)
            for (e in store.list().filter { it.dirty }) {
                if (isStopped) return Result.retry()
                val request = PutDataMapRequest.create(Sync.PREFIX+e.id)
                request.dataMap.putString("record",e.toJson())
                Tasks.await(client.putDataItem(request.asPutDataRequest().setUrgent()),20,TimeUnit.SECONDS)
                // Persisted by Data Layer; it does NOT mean it reached Backloggd.
                store.sent(e)
            }
            Catalog.schedule(c)
            return Result.success()
        } catch (_: Exception) {
            return Result.retry()
        }
    }
}
class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context,params) {
    override fun doWork(): Result {
        val c = applicationContext
        if (Sync.isWatch(c)) return Result.success()
        val pending = Store.of(c).list().count { it.state == State.PENDING || it.state == State.FAILED }
        val nm = c.getSystemService(NotificationManager::class.java) ?: return Result.retry()
        if (pending == 0) { nm.cancel(42); return Result.success() }
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            return Result.success()
        val channel = "watchlog_pending"
        nm.createNotificationChannel(NotificationChannel(channel,"Aktarım hatırlatma",NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c,42,Intent(c,MainActivity::class.java).putExtra("transfer_batch",true),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("WatchLog • $pending oyun hazır")
            .setContentText("Toplu Backloggd aktarımını aç.").setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).build()
        nm.notify(42,notification)
        return Result.success()
    }
}
