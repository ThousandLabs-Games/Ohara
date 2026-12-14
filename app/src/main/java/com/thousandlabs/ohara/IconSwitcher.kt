package com.thousandlabs.ohara

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thousandlabs.ohara.data.Prefs
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Les quatre icônes d'Ohara, qui suivent le moment de la journée :
 * matin, le grand arbre-bibliothèque sur son île ; après-midi, la stèle de pierre gravée ;
 * soir, l'intérieur de la bibliothèque ; nuit, l'île sous la lune.
 */
object IconSwitcher {
    enum class Slot(val alias: String, val label: String, val hours: String) {
        MORNING("IconeA", "Matin", "6 h – 12 h"),
        AFTERNOON("IconeB", "Après-midi", "12 h – 18 h"),
        EVENING("IconeC", "Soir", "18 h – 21 h"),
        NIGHT("IconeD", "Nuit", "21 h – 6 h")
    }

    /** -1 : automatique selon l'heure ; sinon l'icône choisie reste fixe. */
    var fixed: Int get() = Prefs.getInt("icon_fixed", -1); set(v) = Prefs.putInt("icon_fixed", v)

    fun slotFor(hour: Int): Slot = when (hour) {
        in 6..11 -> Slot.MORNING
        in 12..17 -> Slot.AFTERNOON
        in 18..20 -> Slot.EVENING
        else -> Slot.NIGHT
    }

    fun wanted(): Slot = Slot.entries.getOrNull(fixed) ?: slotFor(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun current(context: Context): Slot? {
        val pm = context.packageManager
        return Slot.entries.firstOrNull { s ->
            val st = pm.getComponentEnabledSetting(ComponentName(context, "${context.packageName}.${s.alias}"))
            st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && s == Slot.MORNING)
        }
    }

    /** Vrai si l'icône affichée n'est plus celle qu'il faudrait (heure passée ou choix manuel). */
    fun needsChange(context: Context): Boolean = runCatching { current(context) != wanted() }.getOrDefault(false)

    /** Minutes jusqu'au prochain changement de tranche horaire (6 h, 12 h, 18 h, 21 h). */
    private fun minutesToNextSlot(): Long {
        val now = Calendar.getInstance()
        val h = now.get(Calendar.HOUR_OF_DAY); val m = now.get(Calendar.MINUTE)
        val next = listOf(6, 12, 18, 21).firstOrNull { it > h } ?: 30 // 30 = 6 h le lendemain
        return ((next - h) * 60L - m).coerceAtLeast(1)
    }

    /** Heure exacte (en millisecondes) du prochain changement de tranche, à la minute pile. */
    private fun nextSlotAt(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.SECOND, 5); c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.MINUTE, minutesToNextSlot().toInt())
        return c.timeInMillis
    }

    /** Moment où Ohara est passée en arrière-plan (0 : au premier plan ou fermée). */
    @Volatile var backgroundSince = 0L

    /**
     * Peut-on changer l'icône maintenant sans gêner ? Oui si Ohara est fermée ; si elle est
     * en arrière-plan, seulement écran éteint ou après 10 minutes sans y revenir, et jamais
     * pendant un téléchargement ni avec des onglets privés ouverts. Votre position de lecture et vos onglets sont enregistrés
     * à chaque sortie : Ohara les retrouve à la réouverture.
     */
    fun safeNow(context: Context): Boolean {
        if (com.thousandlabs.ohara.ui.Locker.activity == null) return true
        if (com.thousandlabs.ohara.ui.ReadTracker.foreground) return false
        val downloading = runCatching {
            com.thousandlabs.ohara.download.Downloads.jobs.value.any {
                it.state == com.thousandlabs.ohara.download.DownloadJob.State.RUNNING ||
                    it.state == com.thousandlabs.ohara.download.DownloadJob.State.WAITING
            }
        }.getOrDefault(false)
        if (downloading) return false
        // Les onglets privés ne sont jamais gardés : on ne ferme pas Ohara tant qu'il y en a.
        if (runCatching { com.thousandlabs.ohara.ui.BrowserHolder.tabs.any { it.private } }.getOrDefault(true)) return false
        val screenOff = runCatching { !(context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive }.getOrDefault(false)
        val since = backgroundSince
        return screenOff || (since > 0 && System.currentTimeMillis() - since >= 10 * 60_000L)
    }

    /** Change l'icône si elle n'est plus la bonne et si le moment s'y prête. */
    fun tryApply(context: Context) {
        if (needsChange(context) && safeNow(context)) apply(context)
    }

    /** Active la bonne icône (la nouvelle d'abord, puis on éteint les autres : il y en a toujours une). */
    fun apply(context: Context) {
        val target = wanted()
        if (current(context) == target) return
        val pm = context.packageManager
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context, "${context.packageName}.${target.alias}"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
            )
            for (s in Slot.entries) if (s != target) pm.setComponentEnabledSetting(
                ComponentName(context, "${context.packageName}.${s.alias}"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
            )
        }
    }

    /**
     * Trois filets de sécurité, pour que l'icône change toute seule :
     * 1. un réveil Android à l'heure pile de chaque tranche (il passe même en mode économie) ;
     * 2. une vérification toutes les 15 minutes en secours ;
     * 3. un contrôle à chaque extinction de l'écran, quand Ohara est restée ouverte en arrière-plan.
     * Le réveil est reprogrammé après un redémarrage du téléphone, une mise à jour ou un changement d'heure.
     */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        val req = PeriodicWorkRequestBuilder<IconWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork("icone_du_moment", ExistingPeriodicWorkPolicy.UPDATE, req)
        wm.cancelUniqueWork("icone_tranche") // remplacé par le réveil Android, plus ponctuel
        scheduleNextSlot(context)
        listenScreenOff(context)
    }

    fun scheduleNextSlot(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context, 7301, Intent(context, IconReceiver::class.java).setAction(IconReceiver.ACTION_SLOT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = nextSlotAt()
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure { runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } }
    }

    private var screenReceiver: BroadcastReceiver? = null

    private fun listenScreenOff(context: Context) {
        if (screenReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { runCatching { tryApply(c.applicationContext) } }
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context.applicationContext, r, IntentFilter(Intent.ACTION_SCREEN_OFF),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiver = r
        }
    }

    /**
     * Appelé quand Ohara passe en arrière-plan avec une icône à changer : si l'appli est ensuite
     * balayée des applis récentes, le changement se fait une minute plus tard ; sinon il attend
     * l'extinction de l'écran (ou 10 minutes sans revenir dans Ohara).
     */
    fun scheduleSoon(context: Context) {
        val req = OneTimeWorkRequestBuilder<IconWorker>().setInitialDelay(1, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniqueWork("icone_bientot", ExistingWorkPolicy.REPLACE, req)
        val later = OneTimeWorkRequestBuilder<IconWorker>().setInitialDelay(11, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniqueWork("icone_apres_pause", ExistingWorkPolicy.REPLACE, later)
    }
}

class IconWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        IconSwitcher.tryApply(applicationContext)
        // le réveil de la prochaine tranche est vérifié à chaque passage (il saute si Android l'a annulé)
        runCatching { IconSwitcher.scheduleNextSlot(applicationContext) }
        return Result.success()
    }
}

/** Réveil de tranche horaire, redémarrage du téléphone, mise à jour d'Ohara, changement d'heure. */
class IconReceiver : BroadcastReceiver() {
    companion object { const val ACTION_SLOT = "com.thousandlabs.ohara.ICONE_TRANCHE" }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_SLOT, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, "android.intent.action.QUICKBOOT_POWERON" -> {
                runCatching { com.thousandlabs.ohara.data.Prefs.init(app) }
                runCatching { IconSwitcher.tryApply(app) }
                runCatching { IconSwitcher.schedule(app) }
            }
        }
    }
}
