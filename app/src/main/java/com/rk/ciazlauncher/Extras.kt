package com.rk.ciazlauncher

import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.Window
import android.widget.TextView
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.*

// name -> background, card, button (dark mode)
val THEMES = linkedMapOf(
    "Midnight" to arrayOf("#000000", "#0A0D14", "#151C2B"),
    "Carbon Red" to arrayOf("#0E0A0B", "#1C1315", "#322024"),
    "Ocean" to arrayOf("#06121C", "#0C2233", "#143750"),
    "Forest" to arrayOf("#08120D", "#11231A", "#1B3828"),
    "Royal Purple" to arrayOf("#000000", "#1D1035", "#35205E"), "Sunset" to arrayOf("#000000", "#2E1420", "#5A2732"),
    "Teal" to arrayOf("#000000", "#062B2B", "#0E4D4A"), "Gold" to arrayOf("#000000", "#2A2208", "#4D3F0F"),
    "Rose" to arrayOf("#000000", "#2F0F22", "#561C3F"), "Steel" to arrayOf("#000000", "#1E252D", "#37434F"))

val NEON = linkedMapOf("Neon Blue" to 0xFF00B7FF.toInt(), "Neon Pink" to 0xFFFF2D95.toInt(),
    "Neon Green" to 0xFF39FF14.toInt(), "Purple" to 0xFFB14CFF.toInt(), "Amber" to 0xFFFFB300.toInt(),
    "Red" to 0xFFFF1744.toInt(), "White" to 0xFFFFFFFF.toInt())

fun MainActivity.speedoMenu() {
    val items = arrayOf("Unit label colour", "Live speed colour", "Shortcut icons", "Welcome seconds", "Welcome voice", "Floating Home button", "Your name", "Name colour", "Speedometer type", "Road scenery", "Car type", "Car colour", "Background visibility %", "Sky colour")
    menu("Speedometer, icons & Home", items.toList()) { i ->
        when (i) {
            0 -> pickNeon("gauge", "Match accent")
            1 -> pickNeon("digits", "By speed")
            2 -> choose("icons", listOf("Colour set", "App's own"))
            3 -> choose("secs", listOf("5", "8", "10", "15"))
            4 -> choose("voice", listOf("On", "Off"))
            6 -> ask("Name on home screen", listOf("Name"), listOf(prefs.getString("name", "RAJNISH")!!)) { put("name", it[0]) }
            7 -> pickNeon("namec", "Rainbow")
            8 -> choose("meter", listOf("Digital", "Analog", "Both"))
            9 -> choose("scene", listOf("Hills", "Seaside", "City"))
            10 -> choose("car", listOf("Sedan", "SUV", "Hatchback"))
            11 -> colorPicker("Car colour", "carc", null)
            12 -> choose("backa", listOf("0", "25", "60", "100"))
            13 -> pickNeon("sky", "Auto")
            else -> {
                val on = !prefs.getBoolean("bubble", false)
                prefs.edit().putBoolean("bubble", on).apply()
                msg(if (on) "Floating Home on" else "Floating Home off")
                if (on && !android.provider.Settings.canDrawOverlays(this)) try {
                    startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")))
                } catch (e: Exception) { msg("Overlay permission screen not available") }
            }
        }
    }.show()
}

fun MainActivity.neon(key: String): Int? {
    val v = prefs.getString(key, "")!!
    return if (v.startsWith("#")) android.graphics.Color.parseColor(v) else NEON[v]
}

fun MainActivity.pickNeon(key: String, first: String) {
    val names = listOf(first, "Pick with slider") + NEON.keys
    menu("Choose", names.toTypedArray().toList()) { i ->
        if (i == 1) colorPicker("Pick colour", key, null) else put(key, names[i])
    }.show()
}

fun MainActivity.colorPicker(title: String, key: String, preset: (() -> Unit)?) {
    val hsv = floatArrayOf(210f, 1f, 1f)
    val saved = prefs.getString(key, "")!!
    if (saved.startsWith("#")) android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(saved), hsv)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 16, 32, 16) }
    val swatch = android.view.View(this)
    box.addView(swatch, -1, 90)
    fun show() = swatch.setBackgroundColor(android.graphics.Color.HSVToColor(hsv))
    listOf("Colour", "Strength", "Brightness").forEachIndexed { i, name ->
        val max = if (i == 0) 360f else 1f
        box.addView(TextView(this).apply { text = name })
        box.addView(android.widget.SeekBar(this).apply {
            this.max = 360
            progress = (hsv[i] / max * 360).toInt()
            setPadding(24, 20, 24, 20)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, user: Boolean) { hsv[i] = p / 360f * max; show() }
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
            })
        })
    }
    show()
    val dialog = AlertDialog.Builder(this).setTitle(title).setView(android.widget.ScrollView(this).apply { addView(box) })
        .setPositiveButton("OK") { _, _ -> put(key, "#%06X".format(0xFFFFFF and android.graphics.Color.HSVToColor(hsv))) }
        .setNegativeButton("Cancel", null)
    if (preset != null) dialog.setNeutralButton("Presets") { _, _ -> preset() }
    dialog.show()
}

fun MainActivity.menu(title: String, items: List<String>, pick: (Int) -> Unit): AlertDialog.Builder {
    val colors = intArrayOf(0xFF4FC3F7.toInt(), 0xFFFF80AB.toInt(), 0xFF69F0AE.toInt(), 0xFFFFD54F.toInt(), 0xFFB388FF.toInt())
    val font = Typeface.createFromAsset(assets, "fonts/rajdhani.ttf")
    val list = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
        override fun getView(i: Int, v: android.view.View?, g: android.view.ViewGroup): android.view.View =
            (super.getView(i, v, g) as TextView).apply {
                setTextColor(colors[i % colors.size]); textSize = 24f; setTypeface(font, Typeface.BOLD)
            }
    }
    return AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title)
        .setAdapter(list) { _, i -> pick(i) }
}

val REMINDERS = listOf("Insurance", "PUC", "Service")

fun MainActivity.msg(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun MainActivity.welcome() {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val g = if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening"
    val text = prefs.getString("welcome", "")!!.ifEmpty { "Welcome to your Ciaz. Drive safe." }
    val d = resources.displayMetrics.density
    fun line(t: String, sp: Float, color: Int) = TextView(this).apply {
        this.text = t; textSize = sp; gravity = Gravity.CENTER; setTextColor(color)
        typeface = Typeface.createFromAsset(assets, "fonts/orbitron.ttf")
        setShadowLayer(24f, 0f, 0f, color)
    }
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding((32 * d).toInt(), (32 * d).toInt(), (32 * d).toInt(), (32 * d).toInt())
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF12002F.toInt(), 0xFF6A11CB.toInt(), 0xFF0061FF.toInt(), 0xFFFF2D75.toInt())).apply {
            cornerRadius = 32 * d; setStroke((3 * d).toInt(), 0xFF00E5FF.toInt())
        }
        addView(line(g.uppercase(), 40f, 0xFFFFD54F.toInt()))
        addView(line("CIAZ", 68f, 0xFF00E5FF.toInt()))
        addView(line(text, 24f, 0xFFFFFFFF.toInt()))
    }
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(card)
    var tts: TextToSpeech? = null
    if (prefs.getString("voice", "On") == "On") tts = TextToSpeech(applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) tts?.let {
            it.language = Locale("en", "IN")
            it.speak("$g! $text", TextToSpeech.QUEUE_FLUSH, null, "welcome")
        }
    }
    val close = Runnable { if (dialog.isShowing && !isDestroyed) dialog.dismiss() }
    dialog.setOnDismissListener { card.removeCallbacks(close); tts?.shutdown() }
    card.setOnClickListener { dialog.dismiss() }
    dialog.show()
    dialog.window?.setBackgroundDrawable(ColorDrawable(0))
    dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.82f).toInt(), -2)
    card.alpha = 0f; card.scaleX = 0.7f; card.scaleY = 0.7f
    card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).start()
    card.postDelayed(close, prefs.getString("secs", "8")!!.toLong() * 1000)
}

fun MainActivity.ask(title: String, hints: List<String>, start: List<String>, done: (List<String>) -> Unit) {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val fields = hints.mapIndexed { i, h ->
        EditText(this).also {
            it.hint = h; it.setText(start.getOrElse(i) { "" })
            it.inputType = InputType.TYPE_CLASS_TEXT; box.addView(it)
        }
    }
    AlertDialog.Builder(this).setTitle(title).setView(box)
        .setPositiveButton("OK") { _, _ -> done(fields.map { it.text.toString().trim() }) }.show()
}

fun MainActivity.extras() {
    val items = arrayOf("Colour theme", "Custom accent colour", "Welcome text", "Upload car logo", "Remove logo",
        "Overspeed alert", "Insurance / PUC / Service dates", "Trip fuel cost", "Save parking spot",
        "Find my car", "Emergency numbers")
    menu("Style & car tools", items.toList()) { i ->
        when (i) {
            0 -> choose("palette", THEMES.keys.toList())
            1 -> colorPicker("Accent colour", "hex") { put("hex", "") }
            2 -> ask("Welcome text", listOf("Message"), listOf(prefs.getString("welcome", "")!!)) { put("welcome", it[0]) }
            3 -> try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 2)
            } catch (e: Exception) { msg("No file picker on this unit") }
            4 -> { deleteFile("logo"); apply() }
            5 -> choose("limit", listOf("0", "60", "80", "100", "120"))
            6 -> ask("Due dates (yyyy-mm-dd)", REMINDERS, REMINDERS.map { prefs.getString(it, "")!! }) { v ->
                REMINDERS.forEachIndexed { n, k -> put(k, v[n]) }
            }
            7 -> ask("Trip fuel cost", listOf("Distance km", "Mileage km/l", "Diesel ₹/litre"),
                listOf("", prefs.getString("kmpl", "")!!, prefs.getString("rate", "")!!)) {
                val d = it[0].toDoubleOrNull(); val m = it[1].toDoubleOrNull(); val r = it[2].toDoubleOrNull()
                if (d != null && m != null && m > 0 && r != null) {
                    put("kmpl", it[1]); put("rate", it[2])
                    msg("%.1f litres, about ₹%.0f".format(d / m, d / m * r))
                } else msg("Enter numbers in all three boxes")
            }
            8 -> lastFix?.let { put("park", "${it.latitude},${it.longitude}"); msg("Parking spot saved") }
                ?: msg("Waiting for GPS")
            9 -> prefs.getString("park", null)?.let {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$it?q=$it(My car)"))) }
                catch (e: Exception) { msg("Car is at $it") }
            } ?: msg("No spot saved")
            else -> AlertDialog.Builder(this).setTitle("India helplines")
                .setMessage("Emergency: 112\nNational Highway helpline: 1033\nAmbulance: 108 (most states)").show()
        }
    }.setNeutralButton("Speedo, icons, Home") { _, _ -> speedoMenu() }.show()
}

fun MainActivity.dueWarnings(): String = REMINDERS.mapNotNull { k ->
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val date = try { f.parse(prefs.getString(k, "")!!) } catch (e: Exception) { null } ?: return@mapNotNull null
    val days = (date.time - f.parse(f.format(Date()))!!.time) / 86400000
    if (days > 15) null else if (days < 0) "⚠ $k overdue" else "⚠ $k in ${days}d"
}.joinToString("  ")
