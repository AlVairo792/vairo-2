package com.juli.mlcall

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private var overlay: TextView? = null
    private lateinit var wm: WindowManager

    private val thread = HandlerThread("scan").apply { start() }
    private val bg = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val engine = CallEngine()
    private val decision = DecisionEngine()
    private val scout = MinimapScout()

    @Volatile private var busy = false
    @Volatile private var busyGold = false
    @Volatile private var running = false
    @Volatile private var lastSpoken = 0L
    @Volatile private var gameSec = 0
    private var tick = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotif()
        val code = intent?.getIntExtra("code", 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33)
            intent?.getParcelableExtra("data", Intent::class.java)
        else @Suppress("DEPRECATION") intent?.getParcelableExtra("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) {
                val r = tts.setLanguage(Locale("id", "ID"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
                    tts.setLanguage(Locale.getDefault())
                ttsReady = true
                say("ML Call siap")
            }
        }
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showOverlay()

        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data).also {
            it.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, main) // wajib di Android 14+
        }

        val dm = resources.displayMetrics
        val w = maxOf(dm.widthPixels, dm.heightPixels) / 2
        val h = minOf(dm.widthPixels, dm.heightPixels) / 2
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        display = projection!!.createVirtualDisplay(
            "mlcall", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, bg
        )
        running = true
        bg.post(scanLoop)
        return START_NOT_STICKY
    }

    private val scanLoop = object : Runnable {
        override fun run() {
            if (!running) return
            scanOnce()
            bg.postDelayed(this, Config.SCAN_INTERVAL_MS)
        }
    }

    private fun crop(full: Bitmap, w: Int, h: Int, l: Float, t: Float, r: Float, b: Float): Bitmap =
        Bitmap.createBitmap(
            full, (l * w).toInt(), (t * h).toInt(),
            ((r - l) * w).toInt().coerceAtLeast(1), ((b - t) * h).toInt().coerceAtLeast(1)
        )

    private fun scanOnce() {
        val img = reader?.acquireLatestImage() ?: return
        tick++
        var timerBmp: Bitmap? = null
        var miniBmp: Bitmap? = null
        var goldBmp: Bitmap? = null
        var isBlack = false
        try {
            val p = img.planes[0]
            val pad = (p.rowStride - p.pixelStride * img.width) / p.pixelStride
            val full = Bitmap.createBitmap(img.width + pad, img.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(p.buffer)
            val w = img.width
            val h = img.height

            val c = crop(full, w, h, Config.TIMER_L, Config.TIMER_T, Config.TIMER_R, Config.TIMER_B)
            timerBmp = Bitmap.createScaledBitmap(c, c.width * 3, c.height * 3, true)
            miniBmp = crop(full, w, h, Config.MINI_L, Config.MINI_T, Config.MINI_R, Config.MINI_B)
            if (tick % 2 == 0) {
                val g = crop(full, w, h, Config.GOLD_L, Config.GOLD_T, Config.GOLD_R, Config.GOLD_B)
                goldBmp = Bitmap.createScaledBitmap(g, g.width * 3, g.height * 3, true)
            }

            val px = IntArray(100)
            Bitmap.createScaledBitmap(full, 10, 10, false).getPixels(px, 0, 10, 0, 0, 10, 10)
            isBlack = px.all { (it and 0x00FFFFFF) == 0 }
        } finally { img.close() }

        if (!busy && timerBmp != null) {
            busy = true
            val mini = miniBmp
            recognizer.process(InputImage.fromBitmap(timerBmp, 0))
                .addOnSuccessListener { res ->
                    val sec = parseTime(res.text)
                    if (sec == null) {
                        val msg = if (isBlack) "Layar hitam (diproteksi?)"
                        else "Timer tidak terbaca. OCR: '" + res.text.replace("\n", " ").take(20) + "'"
                        main.post { overlay?.text = msg }
                    } else {
                        gameSec = sec
                        val now = SystemClock.elapsedRealtime()
                        val score = parseScore(res.text)
                        val dec = decision.feed(sec, score?.first, score?.second, now)
                        val obj = engine.onGameTime(sec, now)?.let { c ->
                            decision.objectiveAdvice()?.let { "$c. $it" } ?: c
                        }
                        val scoutCall = if (mini != null) scout.analyze(mini, sec) else null
                        val call = obj ?: scoutCall ?: dec
                        if (call != null) say(call)
                        else main.post {
                            if (SystemClock.elapsedRealtime() - lastSpoken > 4000)
                                overlay?.text = "⏱ %d:%02d".format(sec / 60, sec % 60)
                        }
                    }
                }
                .addOnCompleteListener { busy = false }
        }

        if (!busyGold && goldBmp != null) {
            busyGold = true
            recognizer.process(InputImage.fromBitmap(goldBmp, 0))
                .addOnSuccessListener { res ->
                    val gold = parseGold(res.text)
                    decision.feedGold(gameSec, gold, SystemClock.elapsedRealtime())?.let { say(it) }
                }
                .addOnCompleteListener { busyGold = false }
        }
    }

    /** Ambil pola mm:ss dari teks OCR. */
    private fun parseTime(raw: String): Int? {
        val m = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})").find(raw) ?: return null
        val mm = m.groupValues[1].toInt()
        val ss = m.groupValues[2].toInt()
        if (ss > 59 || mm > 60) return null
        return mm * 60 + ss
    }

    /** Ambil dua angka kill dari teks OCR setelah timer dibuang. */
    private fun parseScore(raw: String): Pair<Int, Int>? {
        val noTime = raw.replace(Regex("\\d{1,2}\\s*[:.]\\s*\\d{2}"), " ")
        val nums = Regex("\\d{1,3}").findAll(noTime).map { it.value.toInt() }.toList()
        return if (nums.size >= 2) nums[0] to nums[1] else null
    }

    /** Baca gold: "1234", "1,234", atau "1.2k". */
    private fun parseGold(raw: String): Int? {
        val t = raw.replace(" ", "")
        Regex("(\\d+(?:[.,]\\d+)?)[kK]").find(t)?.let {
            return (it.groupValues[1].replace(',', '.').toDouble() * 1000).toInt()
        }
        Regex("\\d{1,2}[.,]?\\d{3}|\\d{3,5}").find(t)?.let {
            return it.value.replace(".", "").replace(",", "").toIntOrNull()
        }
        return null
    }

    private fun say(text: String) {
        lastSpoken = SystemClock.elapsedRealtime()
        main.post { overlay?.text = text }
        if (ttsReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "call")
    }

    private fun showOverlay() {
        overlay = TextView(this).apply {
            text = "ML Call aktif"; setTextColor(Color.WHITE); textSize = 16f
            setBackgroundColor(0x99000000.toInt()); setPadding(24, 12, 24, 12)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 80 }
        wm.addView(overlay, lp)
    }

    private fun startForegroundNotif() {
        val ch = "mlcall"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "ML Call", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("ML Call berjalan").setSmallIcon(android.R.drawable.ic_media_play).build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, n)
    }

    override fun onDestroy() {
        running = false
        display?.release(); reader?.close(); projection?.stop()
        overlay?.let { runCatching { wm.removeView(it) } }
        if (ttsReady) tts.shutdown()
        recognizer.close(); thread.quitSafely()
        super.onDestroy()
    }
}
