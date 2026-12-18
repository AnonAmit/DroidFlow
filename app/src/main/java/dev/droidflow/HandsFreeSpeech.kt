package dev.droidflow

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.*
import android.speech.*

/** User-started, visible microphone session. Never restart on boot or process death. */
class HandsFreeSpeech : Service() {
    companion object {
        const val CHANNEL="droidflow_voice"
        fun supported(context: Context) = Build.VERSION.SDK_INT>=31 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        fun available(context: Context): Boolean {
            val manager=context.getSystemService(NotificationManager::class.java)
            return supported(context) && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED &&
                manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }
    }
    private val handler=Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer?=null
    private var errors=0
    private var generation=0
    private var bound: ControlService?=null
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller=ControlService.connection.value
        if(Build.VERSION.SDK_INT<31 || intent?.action=="end" || controller==null || !controller.micRequested || !available(this)) {
            if(intent?.action=="end") controller?.endSession() else controller?.voiceFailed()
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val manager=getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"Hands-free voice",NotificationManager.IMPORTANCE_LOW))
            val options=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val stop=PendingIntent.getService(this,1,Intent(this,javaClass).setAction("end"),options)
            val open=PendingIntent.getActivity(this,2,Intent(this,MainActivity::class.java).setAction("dev.droidflow.MANAGE_VOICE"),options)
            val notification=Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.mark).setContentTitle("DroidFlow is listening")
                .setContentText("On-device speech · Tap to manage your session")
                .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(Notification.Action.Builder(null,"Stop session",stop).build())
                .apply { if(Build.VERSION.SDK_INT>=31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
                .build()
            startForeground(91,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            bound=controller
            controller.onVoiceGate { enabled ->
                reset()
                if(enabled) handler.postDelayed({ listen() },180)
            }
            listen()
        } catch (_: Exception) { controller.voiceFailed(); stopSelf() }
        return START_NOT_STICKY
    }
    private fun reset() {
        generation++
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer=null
    }
    private fun listen() {
        val control=bound ?: return
        if(!control.micRequested || !available(this) || getSystemService(KeyguardManager::class.java).isDeviceLocked ||
            Build.VERSION.SDK_INT<31) {
            control.voiceFailed(); stopSelf(); return
        }
        if(!control.recordingAllowed) return
        val token=++generation
        fun active()=generation==token && control.recordingAllowed
        fun again(delayMs: Long, rebuild: Boolean=false) {
            if(rebuild) reset() else generation++
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({ listen() },delayMs)
        }
        fun transcript(bundle: Bundle?)=bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.trim()?.take(500).orEmpty()
        try {
            val engine=recognizer ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer=engine
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { if(active()) control.readyForVoice() }
                override fun onBeginningOfSpeech() {}
                override fun onEndOfSpeech() { if(active()) control.level(0f) }
                override fun onRmsChanged(rmsdB: Float) { if(active()) control.level((rmsdB+2f)/12f) }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    val phrase=transcript(partialResults)
                    if(!active() || phrase.isEmpty()) return
                    if(phrase.trimEnd('.').equals("stop",true)) {
                        control.endSession()
                        return
                    }
                    control.partial(phrase)
                }
                override fun onResults(results: Bundle?) {
                    if(!active()) return
                    errors=0
                    val text=transcript(results)
                    if(text.isNotBlank()) control.submit(text)
                    if(active()) again(180)
                }
                override fun onError(error: Int) {
                    if(!active()) return
                    when(error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            errors=0; control.silence(); again(320)
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT,
                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
                            if(++errors<=5) again(errors*1100L,true) else control.voiceFailed()
                        else -> control.voiceFailed()
                    }
                }
            })
            // Recover from recognizers that fail to deliver any terminal callback.
            handler.postDelayed({ if(active()) again(300,true) },45_000)
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true))
        } catch (_: Exception) { control.voiceFailed(); stopSelf() }
    }
    override fun onDestroy() {
        bound?.onVoiceGate(null)
        reset()
        bound?.let { if(it.micRequested) it.voiceFailed() }
        bound=null
        super.onDestroy()
    }
}
