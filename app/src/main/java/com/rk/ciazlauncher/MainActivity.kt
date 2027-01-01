package com.rk.ciazlauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.service.notification.StatusBarNotification
import android.graphics.LinearGradient
import android.graphics.Shader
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

class MediaListener : NotificationListenerService() {
    companion object { var onMessage: ((String, String, String) -> Unit)? = null }
    override fun onNotificationPosted(n: StatusBarNotification) {
        if (!n.packageName.startsWith("com.whatsapp") || n.isOngoing ||
            n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val x = n.notification.extras
        onMessage?.invoke(n.packageName, x.getCharSequence("android.title")?.toString() ?: "",
            x.getCharSequence("android.text")?.toString() ?: return)
    }
}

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
        override fun onPlaybackStateChanged(s: PlaybackState?) = showTrack()
        override fun onSessionDestroyed() = bind(null)
    }
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { bind(it) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.main)
        speed = findViewById(R.id.speed)
        if (b == null) welcome()
        click(R.id.title) { if (!hasAccess()) system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        findViewById<View>(R.id.title).setOnLongClickListener { pick("player"); true }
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
            click(id) { if (i == 4) trip() else prefs.getString("s$i", null)?.let { open(it) } ?: pick("s$i") }
            if (i != 4) findViewById<View>(id).setOnLongClickListener { pick("s$i"); true }
        }
        if (!hasGps()) requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION), 1)
    }

    private var bubble: View? = null

    private fun launchers() = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != packageName }
        .map { it.loadLabel(packageManager).toString() to ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString() }

    private fun findAuto(): String? {
        val all = launchers().filter { a -> listOf("carplay", "apple").none { it in a.first.lowercase() } }
        return (all.firstOrNull { "android auto" in it.first.lowercase() }
            ?: all.firstOrNull { a -> autoApps.any { a.second.startsWith("$it/") } }
            ?: all.firstOrNull { a -> listOf("zlink", "carlink", "tlink", "speedplay").any { it in a.second.lowercase() } })?.second
    }

    private var note: View? = null

    private fun banner(pkg: String, who: String, what: String) {
        val v = TextView(this).apply {
            text = "WhatsApp · $who\n$what"; textSize = 22f; maxLines = 3
            setTextColor(Color.WHITE); setPadding(32, 24, 32, 24)
            background = grad(Color.parseColor("#075E54"), Color.parseColor("#25D366"), Color.WHITE)
        }
        (note?.parent as? ViewGroup)?.removeView(note)
        note = v
        val gone = Runnable { (v.parent as? ViewGroup)?.removeView(v) }
        v.setOnClickListener { gone.run(); open(pkg) }
        addContentView(v, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        v.postDelayed(gone, 8000)
    }

    private fun hasAccess() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        ?.contains("$packageName/") == true

    private fun trip() {
        val on = prefs.getBoolean("t_on", false)
        val km = prefs.getFloat("t_dist", 0f) / 1000
        val min = prefs.getLong("t_time", 0) / 60000
        val avg = if (min > 0) km * 60 / min else 0f
        val kmpl = prefs.getString("kmpl", "")!!.toFloatOrNull()
        val rate = prefs.getString("rate", "")!!.toFloatOrNull()
        val cost = if (kmpl != null && kmpl > 0 && rate != null) "\nDiesel about ₹%.0f".format(km / kmpl * rate) else ""
        AlertDialog.Builder(this).setTitle(if (on) "Trip running" else "Trip stopped")
            .setMessage("Distance %.1f km\nMoving time %d min\nAverage %.0f km/h\nTop %.0f km/h".format(km, min, avg, prefs.getFloat("t_max", 0f)) + cost)
            .setPositiveButton(if (on) "Stop" else "Start") { _, _ ->
                if (!hasGps()) msg("Allow location first") else {
                    prefs.edit().putBoolean("t_on", !on).apply(); tripService(); apply()
                }
            }
            .setNeutralButton("Reset") { _, _ -> prefs.edit().remove("t_dist").remove("t_time").remove("t_max").apply(); apply() }
            .setNegativeButton("Close", null).show()
    }

    private fun tripService() {
        val i = Intent(this, TripService::class.java)
        if (!prefs.getBoolean("t_on", false)) stopService(i)
        else if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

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
            has("equal", "dsp") -> R.drawable.ic_settings
            has("setting") -> R.drawable.ic_app_gear
            has("video", "youtube", "player") && !has("music") -> R.drawable.ic_app_video
            has("music", "spotify", "audio", "gaana", "saavn", "wynk") -> R.drawable.ic_app_music
            has("bluetooth", ".bt") -> R.drawable.ic_app_wireless
            has("file", "explorer") -> R.drawable.ic_app_files
            has("dialer", "phone") -> R.drawable.ic_app_phone
            has("chrome", "browser") -> R.drawable.ic_app_web
            else -> 0
        }
        if (res != 0 && prefs.getString("icons", "Colour set") == "Colour set") return getDrawable(res)!!.mutate()
        return try { ComponentName.unflattenFromString(p)?.let { packageManager.getActivityIcon(it) } ?: packageManager.getApplicationIcon(p) } catch (e: PackageManager.NameNotFoundException) { null }
    }

    override fun onResume() {
        super.onResume()
        hideBubble()
        apply(); startGps(); if (hasGps()) tripService()
        MediaListener.onMessage = ::banner
        try {
            val me = ComponentName(this, MediaListener::class.java)
            sessions.addOnActiveSessionsChangedListener(sessionListener, me)
            bind(sessions.getActiveSessions(me))
        } catch (e: SecurityException) { bind(null) }
    }

    override fun onPause() {
        showBubble()
        MediaListener.onMessage = null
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
        findViewById<SceneView>(R.id.scene).kmh = 0f
        if (hasGps() && lm.allProviders.contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { startGps() }

    override fun onLocationChanged(l: Location) {
        val v = l.speed * if (speed.unit == "mph") 2.23694f else 3.6f
        speed.speed = if (v < 2f) 0f else v
        speed.locked = true; speed.invalidate()
        findViewById<SceneView>(R.id.scene).kmh = if (l.speed < 0.6f) 0f else l.speed * 3.6f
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
        text(R.id.title, m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: if (hasAccess()) "Hold here to pick your music app" else "Tap here to allow music & WhatsApp")
        text(R.id.artist, m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "")
        findViewById<ImageView>(R.id.art).setImageBitmap(
            m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART))
    }

    private fun key(code: Int) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val chosen = prefs.getString("player", null)?.substringBefore('/')
        val live = media?.takeIf {
            it.playbackState?.state == PlaybackState.STATE_PLAYING ||
                (!audio.isMusicActive && (chosen == null || it.packageName == chosen))
        }
        if (live == null && chosen != null && !audio.isMusicActive && code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            startPlayer(chosen)
            return
        }
        for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val e = KeyEvent(a, code)
            live?.dispatchMediaButtonEvent(e) ?: audio.dispatchMediaKeyEvent(e)
        }
    }

    private fun startPlayer(pkg: String) {
        open(prefs.getString("player", pkg)!!)
        speed.postDelayed({
            for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) sendBroadcast(
                Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PLAY)))
        }, 3000)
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
        val fg = Color.parseColor(if (dark) "#FFFFFF" else "#000000")
        val accent = Color.parseColor(prefs.getString("hex", "")!!.ifEmpty { accents[prefs.getString("accent", "Nexa Blue")] ?: "#2F7BFF" })
            .let { if (!dark && it == Color.WHITE) fg else it }
        tint = accent
        paint(findViewById(R.id.root), dark, fg)
        speed.fg = fg; speed.accent = accent
        speed.gauge = neon("gauge") ?: 0
        speed.numColor = neon("digits") ?: 0
        speed.style = prefs.getString("meter", "Digital")!!
        speed.invalidate()
        findViewById<SceneView>(R.id.scene).let {
            it.scene = prefs.getString("scene", "Hills")!!
            it.car = prefs.getString("car", "Sedan")!!
            it.paintColor = neon("carc") ?: Color.parseColor("#E53935")
            it.night = dark
            it.backAlpha = prefs.getString("backa", "60")!!.toInt() * 255 / 100
            it.sky = neon("sky") ?: 0
            it.invalidate()
        }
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
        if (v is TextView) { v.setTextColor(fg); v.setTypeface(rajdhani, Typeface.BOLD) }
        val card = v.tag == "card"
        if (card || v is Button) {
            val base = Color.parseColor(if (card) { if (dark) theme()[1] else "#FFFFFF" } else { if (dark) theme()[2] else "#FFFFFF" })
            v.background = grad(base, mix(base, tint, if (!dark || card) 0f else 0.15f), tint)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) paint(v.getChildAt(i), dark, fg)
    }

    private fun dress(id: Int, res: Int, label: String, dp: Int = 22) {
        val b = findViewById<Button>(id)
        val size = (dp * resources.displayMetrics.density).toInt()
        val d = getDrawable(res)!!.mutate()
        d.setTint(b.currentTextColor)
        d.setBounds(0, 0, size, size)
        if (label.isEmpty()) b.setCompoundDrawables(null, d, null, null) else if (dp > 30) b.setCompoundDrawables(null, d, null, null)
        else b.setCompoundDrawables(d, null, null, null)
        b.text = label
        b.setPadding(12, 4, 12, 4)
    }

    private fun decorate(dark: Boolean) {
        val bg = Color.parseColor(if (dark) theme()[0] else "#DCE3F0")
        findViewById<View>(R.id.root).background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(if (dark) Color.BLACK else bg, if (dark) Color.BLACK else bg))
        listOf(R.id.s0, R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5, R.id.auto).forEachIndexed { i, id ->
            val (a, b) = if (i < 6) tiles[i] else "#00B09B" to "#0061FF"
            findViewById<Button>(id).let {
                it.background = grad(Color.parseColor(a), Color.parseColor(b), Color.argb(90, 255, 255, 255))
                it.setTextColor(Color.WHITE)
                val icon = if (i < 6) prefs.getString("s$i", null)?.let { p -> appIcon(p) } else null
                val size = (64 * resources.displayMetrics.density).toInt()
                if (prefs.getString("s$i", null) == null && i < 6) dress(id, R.drawable.ic_add, "Add app", 28)
                else {
                icon?.setBounds(0, 0, size, size)
                it.setCompoundDrawables(null, icon, null, null)
                }
            }
        }
        dress(R.id.auto, R.drawable.ic_car, "Android Auto", 56)
        dress(R.id.prev, R.drawable.ic_prev, "", 40)
        dress(R.id.play, R.drawable.ic_play, "", 40)
        dress(R.id.next, R.drawable.ic_next, "", 40)
        dress(R.id.theme, R.drawable.ic_theme, if (dark) "Day mode" else "Night mode")
        dress(R.id.settings, R.drawable.ic_settings, "Settings")
        dress(R.id.s4, R.drawable.ic_car, "Trip %.1f km".format(prefs.getFloat("t_dist", 0f) / 1000), 56)
        findViewById<TextView>(R.id.s4).let { it.setTypeface(orbitron, Typeface.BOLD); it.textSize = 22f }
        findViewById<Button>(R.id.sign).let { it.setTypeface(orbitron, Typeface.BOLD); it.textSize = 22f }
        listOf(R.id.badge, R.id.title, R.id.auto).forEach { findViewById<TextView>(it).typeface = orbitron }
        listOf(R.id.time, R.id.date, R.id.owner).forEach {
            findViewById<TextView>(it).setTypeface(if (it == R.id.date) rajdhani else orbitron, Typeface.BOLD)
        }
        findViewById<TextView>(R.id.time).textSize = if (prefs.getString("clock", "Both") == "Digital") 52f else 34f
        findViewById<TextView>(R.id.date).textSize = 20f
        findViewById<TextView>(R.id.owner).let {
            it.text = prefs.getString("name", "RAJNISH")
            val c = neon("namec")
            it.setTextColor(c ?: Color.WHITE)
            it.paint.shader = if (c != null) null else LinearGradient(0f, 0f, it.paint.measureText(it.text.toString()), 0f,
                intArrayOf(0xFFFF2D75.toInt(), 0xFFFF9800.toInt(), 0xFF00C853.toInt(), 0xFF2979FF.toInt()), null, Shader.TileMode.MIRROR)
            it.invalidate()
        }
        findViewById<TextView>(R.id.badge).setShadowLayer(18f, 0f, 0f, tint)
        findViewById<TextView>(R.id.time).setShadowLayer(14f, 0f, 0f, tint)
    }

    private fun settings() {
        val items = arrayOf("Theme", "Accent colour", "Speed unit", "Clock style", "12h / 24h",
            "Badge text (blank hides)", "Android Auto app", "Enable media access", "Set as Home app", "Reset")
        menu("Settings", items.toList()) { i ->
            when (i) {
                0 -> choose("mode", listOf("Dark", "Light", "Auto"))
                1 -> colorPicker("Accent colour", "hex") { put("hex", ""); choose("accent", accents.keys.toList()) }
                2 -> choose("unit", listOf("km/h", "mph"))
                3 -> choose("clock", listOf("Both", "Digital", "Analog"))
                4 -> choose("hours", listOf("12h", "24h"))
                5 -> EditText(this).let { e ->
                    e.setText(prefs.getString("badge", "MARUTI SUZUKI · CIAZ"))
                    AlertDialog.Builder(this).setView(e).setPositiveButton("Save") { _, _ -> put("badge", e.text.toString()) }.show()
                }
                6 -> pick("auto")
                7 -> system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                8 -> system(Settings.ACTION_HOME_SETTINGS)
                else -> { prefs.edit().clear().apply(); deleteFile("logo"); tripService(); apply() }
            }
        }.setNeutralButton("Style & car tools") { _, _ -> extras() }.show()
    }

    internal fun choose(k: String, v: List<String>) {
        menu("Choose", v.toTypedArray().toList()) { i -> put(k, v[i]) }.show()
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
        val apps = launchers().sortedBy { it.first.lowercase() }
        menu("Choose app", apps.map { it.first }.toTypedArray().toList()) { i -> put(k, apps[i].second) }.show()
    }

    private fun label(p: String) = try {
        val c = ComponentName.unflattenFromString(p)
        (if (c != null) packageManager.getActivityInfo(c, 0).loadLabel(packageManager)
        else packageManager.getApplicationInfo(p, 0).loadLabel(packageManager)).toString()
        .let { if (it.equals("Home", true)) "Equalizer" else it }
    } catch (e: PackageManager.NameNotFoundException) { "+" }

    private fun open(p: String) {
        try {
            val c = ComponentName.unflattenFromString(p)
            val i = if (c != null) Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            else packageManager.getLaunchIntentForPackage(p)!!
            startActivity(i)
        } catch (e: Exception) { msg("App not found. Long-press to choose again") }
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
