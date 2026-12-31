package com.rk.ciazlauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.*
import android.media.session.MediaController
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Build
import android.graphics.PixelFormat
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.*
import android.widget.*
import java.util.Calendar

class MediaListener : NotificationListenerService()

class MainActivity : Activity(), LocationListener {
    internal val prefs by lazy { getSharedPreferences("cfg", MODE_PRIVATE) }
    private val lm by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val sessions by lazy { getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager }
    private var media: MediaController? = null
    private var tint = 0
    internal var lastFix: Location? = null
    private var warned = false
    private lateinit var speed: SpeedometerView
    private val autoApps = listOf("com.zjinnova.zlink", "com.carletter.carlink",
        "com.google.android.projection.gearhead", "cn.manstep.phonemirrorBox")
    private val accents = linkedMapOf("Nexa Blue" to "#2F7BFF", "Cyan" to "#00C8E0", "Amber" to "#FFB300",
        "Emerald" to "#10B981", "Crimson" to "#DC143C", "Pure White" to "#FFFFFF")

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = showTrack()
        override fun onSessionDestroyed() = bind(null)
    }
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { bind(it) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.main)
        speed = findViewById(R.id.speed)
        if (b == null) welcome()
        click(R.id.prev) { key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        click(R.id.play) { key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        click(R.id.next) { key(KeyEvent.KEYCODE_MEDIA_NEXT) }
        click(R.id.theme) { put("mode", if (isDark()) "Light" else "Dark") }
        click(R.id.settings) { settings() }
        click(R.id.auto) {
            val p = prefs.getString("auto", null) ?: findAuto()
            if (p == null) pick("auto") else open(p)
        }
        listOf(R.id.s0, R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5).forEachIndexed { i, id ->
            click(id) { prefs.getString("s$i", null)?.let { open(it) } ?: pick("s$i") }
            findViewById<View>(id).setOnLongClickListener { pick("s$i"); true }
        }
        if (!hasGps()) requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION), 1)
    }

    private var bubble: View? = null

    private fun findAuto(): String? = autoApps.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
        ?: packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .firstOrNull { r ->
                val n = "${r.activityInfo.packageName} ${r.loadLabel(packageManager)}".lowercase()
                r.activityInfo.packageName != packageName &&
                    listOf("zlink", "android auto", "carlink", "tlink", "speedplay", "carplay").any { it in n }
            }?.activityInfo?.packageName

    private fun showBubble() {
        if (bubble != null || !prefs.getBoolean("bubble", false) || !Settings.canDrawOverlays(this)) return
        val d = resources.displayMetrics.density
        val b = Button(applicationContext).apply {
            text = "HOME"
            setTextColor(Color.WHITE)
            background = grad(Color.parseColor("#FF2D75"), Color.parseColor("#8E2DE2"), Color.WHITE)
            setOnClickListener {
                applicationContext.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams((72 * d).toInt(), (56 * d).toInt(), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        (applicationContext.getSystemService(WINDOW_SERVICE) as WindowManager).addView(b, lp)
        bubble = b
    }

    private fun hideBubble() {
        bubble?.let { (applicationContext.getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) }
        bubble = null
    }

    override fun onDestroy() { hideBubble(); super.onDestroy() }

    private fun appIcon(p: String): android.graphics.drawable.Drawable? {
        val n = "$p ${label(p)}".lowercase()
        fun has(vararg k: String) = k.any { it in n }
        val res = when {
            has("maps", "navi", "waze", "mappls") -> R.drawable.ic_app_maps
            has("radio", "fm") -> R.drawable.ic_app_radio
            has("video", "youtube", "player") && !has("music") -> R.drawable.ic_app_video
            has("music", "spotify", "audio", "gaana", "saavn", "wynk") -> R.drawable.ic_app_music
            has("bluetooth", ".bt") -> R.drawable.ic_app_wireless
            has("file", "explorer") -> R.drawable.ic_app_files
            has("dialer", "phone") -> R.drawable.ic_app_phone
            has("chrome", "browser") -> R.drawable.ic_app_web
            else -> 0
        }
        if (res != 0 && prefs.getString("icons", "Colour set") == "Colour set") return getDrawable(res)
        return try { packageManager.getApplicationIcon(p) } catch (e: PackageManager.NameNotFoundException) { null }
    }

    override fun onResume() {
        super.onResume()
        hideBubble()
        apply(); startGps()
        try {
            val me = ComponentName(this, MediaListener::class.java)
            sessions.addOnActiveSessionsChangedListener(sessionListener, me)
            bind(sessions.getActiveSessions(me))
        } catch (e: SecurityException) { bind(null) }
    }

    override fun onPause() {
        showBubble()
        lm.removeUpdates(this)
        sessions.removeOnActiveSessionsChangedListener(sessionListener)
        media?.unregisterCallback(mediaCallback); media = null
        super.onPause()
    }

    override fun onWindowFocusChanged(f: Boolean) {
        super.onWindowFocusChanged(f)
        @Suppress("DEPRECATION")
        if (f) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }

    @Deprecated("Launcher stays put")
    override fun onBackPressed() {}

    private fun hasGps() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun startGps() {
        speed.locked = false; speed.speed = 0f; speed.invalidate()
        if (hasGps() && lm.allProviders.contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { startGps() }

    override fun onLocationChanged(l: Location) {
        val v = l.speed * if (speed.unit == "mph") 2.23694f else 3.6f
        speed.speed = if (v < 2f) 0f else v
        speed.locked = true; speed.invalidate()
        lastFix = l
        val limit = prefs.getString("limit", "0")!!.toInt()
        val over = limit > 0 && l.speed * 3.6f > limit
        if (over && !warned) {
            ToneGenerator(AudioManager.STREAM_MUSIC, 90).let { t ->
                t.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
                speed.postDelayed({ t.release() }, 900)
            }
            msg("Over $limit km/h")
        }
        warned = over
    }
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) { speed.locked = false; speed.speed = 0f; speed.invalidate() }
    @Deprecated("Needed below API 29")
    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}

    private fun bind(list: List<MediaController>?) {
        media?.unregisterCallback(mediaCallback)
        media = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
        media?.registerCallback(mediaCallback)
        showTrack()
    }

    private fun showTrack() {
        val m = media?.metadata
        text(R.id.title, m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "No track")
        text(R.id.artist, m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "")
        findViewById<ImageView>(R.id.art).setImageBitmap(
            m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART))
    }

    private fun key(code: Int) {
        for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val e = KeyEvent(a, code)
            media?.dispatchMediaButtonEvent(e) ?: (getSystemService(AUDIO_SERVICE) as AudioManager).dispatchMediaKeyEvent(e)
        }
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean = when (code) {
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { key(code); true }
        else -> super.onKeyDown(code, e)
    }

    private fun isDark() = when (prefs.getString("mode", "Dark")) {
        "Light" -> false
        "Auto" -> Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } !in 390 until 1110
        else -> true
    }

    internal fun apply() {
        val dark = isDark()
        val fg = Color.parseColor(if (dark) "#FFFFFF" else "#14171C")
        val accent = Color.parseColor(prefs.getString("hex", "")!!.ifEmpty { accents[prefs.getString("accent", "Nexa Blue")] ?: "#2F7BFF" })
            .let { if (!dark && it == Color.WHITE) fg else it }
        tint = accent
        paint(findViewById(R.id.root), dark, fg)
        speed.fg = fg; speed.accent = accent
        speed.gauge = NEON[prefs.getString("gauge", "")] ?: 0
        speed.numColor = NEON[prefs.getString("digits", "")] ?: 0
        speed.max = prefs.getString("max", "220")!!.toInt()
        speed.unit = prefs.getString("unit", "km/h")!!
        findViewById<AnalogClockView>(R.id.analog).also { it.fg = fg; it.accent = accent; it.invalidate() }
        val h24 = prefs.getString("hours", "12h") == "24h"
        clock(R.id.time, if (h24) "HH:mm" else "h:mm a")
        clock(R.id.date, "EEEE, dd MMM yyyy")
        val style = prefs.getString("clock", "Both")
        findViewById<View>(R.id.analog).visibility = if (style == "Digital") View.GONE else View.VISIBLE
        findViewById<View>(R.id.digital).visibility = if (style == "Analog") View.GONE else View.VISIBLE
        val badge = findViewById<TextView>(R.id.badge)
        badge.text = prefs.getString("badge", "MARUTI SUZUKI · CIAZ")
        badge.setTextColor(accent)
        listOf(R.id.s0, R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5).forEachIndexed { i, id ->
            text(id, prefs.getString("s$i", null)?.let { label(it) } ?: "+")
        }
        decorate(dark)
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifi = cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val bt = Settings.Global.getInt(contentResolver, "bluetooth_on", 0) == 1
        fun dot(on: Boolean) = if (on) "●" else "○"
        text(R.id.status, "Wi-Fi ${dot(wifi)}   BT ${dot(bt)}   GPS ${dot(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))}   ${dueWarnings()}")
        findViewById<ImageView>(R.id.logo).let {
            val bmp = BitmapFactory.decodeFile(getFileStreamPath("logo").path)
            it.setImageBitmap(bmp); it.visibility = if (bmp == null) View.GONE else View.VISIBLE
        }
    }

    private fun theme() = THEMES[prefs.getString("palette", "Midnight")] ?: THEMES.getValue("Midnight")

    private val orbitron by lazy { Typeface.createFromAsset(assets, "fonts/orbitron.ttf") }
    private val rajdhani by lazy { Typeface.createFromAsset(assets, "fonts/rajdhani.ttf") }
    private val tiles = listOf("#FF512F" to "#DD2476", "#11998E" to "#38B56A", "#F7971E" to "#E55D00",
        "#8E2DE2" to "#4A00E0", "#0082C8" to "#0052D4", "#C31432" to "#6A0572")

    private fun grad(a: Int, b: Int, edge: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b)).apply {
        cornerRadius = 28f
        setStroke(2, edge)
    }

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) * (1 - t) + Color.red(b) * t).toInt(),
        (Color.green(a) * (1 - t) + Color.green(b) * t).toInt(),
        (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt())

    private fun paint(v: View, dark: Boolean, fg: Int) {
        if (v is TextView) { v.setTextColor(fg); v.typeface = rajdhani }
        val card = v.tag == "card"
        if (card || v is Button) {
            val base = Color.parseColor(if (card) { if (dark) theme()[1] else "#FFFFFF" } else { if (dark) theme()[2] else "#E1E5EC" })
            v.background = grad(base, mix(base, tint, if (card) 0.22f else 0.3f), mix(base, tint, 0.7f))
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) paint(v.getChildAt(i), dark, fg)
    }

    private fun dress(id: Int, res: Int, label: String, dp: Int = 22) {
        val b = findViewById<Button>(id)
        val size = (dp * resources.displayMetrics.density).toInt()
        val d = getDrawable(res)!!.mutate()
        d.setTint(b.currentTextColor)
        d.setBounds(0, 0, size, size)
        b.setCompoundDrawables(null, d, null, null)
        b.text = label
        b.setPadding(4, 4, 4, 4)
    }

    private fun decorate(dark: Boolean) {
        val bg = Color.parseColor(if (dark) theme()[0] else "#F2F4F7")
        findViewById<View>(R.id.root).background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(bg, mix(bg, tint, 0.25f), bg))
        listOf(R.id.s0, R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5, R.id.auto).forEachIndexed { i, id ->
            val (a, b) = if (i < 6) tiles[i] else "#00B09B" to "#0061FF"
            findViewById<Button>(id).let {
                it.background = grad(Color.parseColor(a), Color.parseColor(b), Color.argb(90, 255, 255, 255))
                it.setTextColor(Color.WHITE)
                val icon = if (i < 6) prefs.getString("s$i", null)?.let { p -> appIcon(p) } else null
                val size = (48 * resources.displayMetrics.density).toInt()
                if (prefs.getString("s$i", null) == null && i < 6) dress(id, R.drawable.ic_add, "Add app", 28)
                else {
                icon?.setBounds(0, 0, size, size)
                it.setCompoundDrawables(null, icon, null, null)
                }
            }
        }
        dress(R.id.auto, R.drawable.ic_car, "Android Auto", 36)
        dress(R.id.prev, R.drawable.ic_prev, "Previous")
        dress(R.id.play, R.drawable.ic_play, "Play / Pause")
        dress(R.id.next, R.drawable.ic_next, "Next")
        dress(R.id.theme, R.drawable.ic_theme, if (dark) "Day mode" else "Night mode")
        dress(R.id.settings, R.drawable.ic_settings, "Settings")
        listOf(R.id.time, R.id.badge, R.id.title, R.id.auto).forEach { findViewById<TextView>(it).typeface = orbitron }
        findViewById<TextView>(R.id.badge).setShadowLayer(18f, 0f, 0f, tint)
        findViewById<TextView>(R.id.time).setShadowLayer(14f, 0f, 0f, tint)
    }

    private fun settings() {
        val items = arrayOf("Theme", "Accent colour", "Speed unit", "Max speed", "Clock style", "12h / 24h",
            "Badge text (blank hides)", "Android Auto app", "Enable media access", "Set as Home app", "Reset")
        AlertDialog.Builder(this).setTitle("Settings").setItems(items) { _, i ->
            when (i) {
                0 -> choose("mode", listOf("Dark", "Light", "Auto"))
                1 -> choose("accent", accents.keys.toList())
                2 -> choose("unit", listOf("km/h", "mph"))
                3 -> choose("max", listOf("180", "200", "220"))
                4 -> choose("clock", listOf("Both", "Digital", "Analog"))
                5 -> choose("hours", listOf("12h", "24h"))
                6 -> EditText(this).let { e ->
                    e.setText(prefs.getString("badge", "MARUTI SUZUKI · CIAZ"))
                    AlertDialog.Builder(this).setView(e).setPositiveButton("Save") { _, _ -> put("badge", e.text.toString()) }.show()
                }
                7 -> pick("auto")
                8 -> system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                9 -> system(Settings.ACTION_HOME_SETTINGS)
                else -> { prefs.edit().clear().apply(); deleteFile("logo"); apply() }
            }
        }.setNeutralButton("Style & car tools") { _, _ -> extras() }.show()
    }

    internal fun choose(k: String, v: List<String>) {
        AlertDialog.Builder(this).setItems(v.toTypedArray()) { _, i -> put(k, v[i]) }.show()
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (req != 2 || res != RESULT_OK) return
        try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            o.inSampleSize = maxOf(1, maxOf(o.outWidth, o.outHeight) / 256)
            o.inJustDecodeBounds = false
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            if (bmp == null) msg("Could not read image")
            else openFileOutput("logo", MODE_PRIVATE).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            apply()
        } catch (e: Exception) { msg("Could not load logo") }
    }

    private fun pick(k: String) {
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }.sortedBy { it.first.lowercase() }
        AlertDialog.Builder(this).setTitle("Choose app")
            .setItems(apps.map { it.first }.toTypedArray()) { _, i -> put(k, apps[i].second) }.show()
    }

    private fun label(p: String) = try {
        packageManager.getApplicationInfo(p, 0).loadLabel(packageManager).toString()
    } catch (e: PackageManager.NameNotFoundException) { "+" }

    private fun open(p: String) {
        packageManager.getLaunchIntentForPackage(p)?.let { startActivity(it) }
            ?: Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
    }

    private fun system(action: String) {
        try { startActivity(Intent(action)) } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Not available on this unit", Toast.LENGTH_LONG).show()
        }
    }

    internal fun put(k: String, v: String) { prefs.edit().putString(k, v).apply(); apply() }
    private fun click(id: Int, f: () -> Unit) = findViewById<View>(id).setOnClickListener { f() }
    private fun text(id: Int, s: String) { findViewById<TextView>(id).text = s }
    private fun clock(id: Int, f: String) = findViewById<TextClock>(id).let { it.format12Hour = f; it.format24Hour = f }
}
