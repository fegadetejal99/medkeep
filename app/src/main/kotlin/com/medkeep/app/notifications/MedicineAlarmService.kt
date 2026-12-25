package com.medkeep.app.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.medkeep.app.R
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.DoseSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MedicineAlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == MedicineAlarmScheduler.ACTION_STOP_ALARM) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }
        val medicineId = intent?.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: run {
            stopSelf(); return START_NOT_STICKY
        }
        val patientId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_PATIENT_ID).orEmpty()
        val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: DoseSlot.MORNING
        val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO).orEmpty()
        val repeatIndex = intent.getIntExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, 0)

        MedicineNotificationHelper.ensureChannels(this)
        val fullScreenPending = PendingIntent.getActivity(
            this, MedicineAlarmScheduler.requestCode(medicineId, slot, "FULLSCREEN"),
            Intent(this, AlarmAlertActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtras(intent)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val takenPending = MedicineAlarmScheduler.buildPendingIntent(this, MedicineAlarmScheduler.ACTION_MARK_TAKEN, medicineId, patientId, slot, dateIso, repeatIndex, "TAKEN")
        val snoozePending = MedicineAlarmScheduler.buildPendingIntent(this, MedicineAlarmScheduler.ACTION_SNOOZE, medicineId, patientId, slot, dateIso, repeatIndex, "SNOOZE")

        val notif = NotificationCompat.Builder(this, MedicineNotificationHelper.CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Time for medicine")
            .setContentText("${slot.label} dose due now")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "MARK TAKEN", takenPending)
            .addAction(0, "SNOOZE", snoozePending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ALARM_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(ALARM_ID, notif)
        }

        scope.launch {
            val med = MedKeepRoomDatabase.getInstance(applicationContext).medKeepDao().getMedicineById(medicineId)
            if (med == null) { stopAlarmAndSelf(); return@launch }
            playAlarmRespectingSystem(med.alarmSoundUri)
            if (med.vibrate) startVibration()
            if (med.repeatUnacked && repeatIndex < med.maxRepeats) {
                MedicineAlarmScheduler.scheduleSnoozeOrRepeat(applicationContext, med, slot, dateIso, med.snoozeMinutes, repeatIndex + 1)
            }
        }
        return START_NOT_STICKY
    }

    private fun playAlarmRespectingSystem(customUri: String?) {
        val am = getSystemService(AudioManager::class.java)
        if ((am?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0) <= 0) return
        val uri = customUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: return
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@MedicineAlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 400), 0))
    }

    private fun stopAlarmAndSelf() {
        runCatching { mediaPlayer?.stop(); mediaPlayer?.release() }
        mediaPlayer = null
        vibrator?.cancel()
        vibrator = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopAlarmAndSelf()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ALARM_ID = 99001
        fun start(context: Context, extras: Intent) {
            ContextCompat.startForegroundService(context, Intent(context, MedicineAlarmService::class.java).apply { putExtras(extras) })
        }
        fun stop(context: Context) {
            context.startService(Intent(context, MedicineAlarmService::class.java).apply { action = MedicineAlarmScheduler.ACTION_STOP_ALARM })
        }
    }
}
