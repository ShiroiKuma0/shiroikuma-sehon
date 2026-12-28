package shiroikuma.sehon.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import shiroikuma.sehon.MainActivity
import shiroikuma.sehon.R
import shiroikuma.sehon.diag.DiagNotice
import shiroikuma.sehon.sk.SkLanguage

/**
 * A long run — a batch of books, a repair of library books — as the system sees it: a notice
 * that says how far it is, with "Stop", and a foreground service behind it, so that the app is
 * not put away while it works with its window closed, and a wake lock, so that it does not stand
 * still while the phone sleeps. The work itself is not done here: the run tells this object
 * where it stands.
 */
object Runs {
    private const val CHANNEL = "runs"
    internal const val ID = 2
    internal const val STOP = "shiroikuma.sehon.run.STOP"

    @Volatile private var stopper: (() -> Unit)? = null

    /** Keeps the processor awake while a run is under way: without it a run stands still as long as the phone sleeps. */
    @Volatile private var awake: PowerManager.WakeLock? = null

    /** The longest a run is kept awake in one piece; the system gives work of this kind no more in a day. */
    private const val AWAKE_MILLIS = 6L * 60 * 60 * 1000
    /** A run is under way. The form waits for it: both work in the same place of the app's cache. */
    var on by mutableStateOf(false)
        private set
    @Volatile internal var service: RunService? = null
    @Volatile private var title = ""
    @Volatile private var done = 0
    @Volatile private var total = 0
    @Volatile private var name = ""

    /** A run begins: [title] is what it does; [stop] ends it after the book it is at. */
    fun begin(context: Context, title: String, total: Int, stop: () -> Unit) {
        val app = context.applicationContext
        this.title = title; this.done = 0; this.total = total; this.name = ""
        stopper = stop
        on = true
        runCatching {
            awake?.takeIf { it.isHeld }?.release()
            awake = app.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shiroikuma.sehon:run")?.apply { setReferenceCounted(false); acquire(AWAKE_MILLIS) }
        }
        // The app's window is in front when a run is started; should the system still refuse, the run goes on without the service.
        runCatching { ContextCompat.startForegroundService(app, Intent(app, RunService::class.java)) }
    }

    /** The run stands at book [done] of [total], which is called [name]. */
    fun update(context: Context, done: Int, total: Int, name: String) {
        if (!on) return
        this.done = done; this.total = total; this.name = name
        val app = context.applicationContext
        if (DiagNotice.allowed(app)) runCatching { app.getSystemService(NotificationManager::class.java)?.notify(ID, notice(app)) }
    }

    /** The run is over, however it ended. */
    fun end(context: Context) {
        on = false
        stopper = null
        runCatching { awake?.takeIf { it.isHeld }?.release() }
        awake = null
        // A service that has not come up yet ends itself when it does.
        service?.finish()
        runCatching { context.applicationContext.getSystemService(NotificationManager::class.java)?.cancel(ID) }
    }

    internal fun stop() { stopper?.invoke() }

    internal fun notice(app: Context): Notification {
        val words = SkLanguage.words(app)
        app.getSystemService(NotificationManager::class.java)?.createNotificationChannel(NotificationChannel(CHANNEL, words.getString(R.string.run_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val halt = PendingIntent.getService(app, 3, Intent(app, RunService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(if (total > 0) "$title: $done / $total" else title)
            .setContentText(name)
            .setProgress(total, done, total <= 0)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, words.getString(R.string.run_stop), halt).build())
            .build()
    }
}

/** Holds the app in the foreground while a run of [Runs] is under way. It does no work of its own. */
class RunService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Runs.STOP) {
            Runs.stop()
            if (!Runs.on) finish()
            return START_NOT_STICKY
        }
        Runs.service = this
        runCatching {
            ServiceCompat.startForeground(this, Runs.ID, Runs.notice(applicationContext), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        }
        if (!Runs.on) finish()
        return START_NOT_STICKY
    }

    /** The system's limit for work of this kind is reached: the run is stopped after the book it is at. */
    override fun onTimeout(startId: Int, fgsType: Int) { Runs.stop(); finish() }

    internal fun finish() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() { if (Runs.service === this) Runs.service = null; super.onDestroy() }
}
