package com.rk.ciazlauncher

import android.app.AlertDialog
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
    "Midnight" to arrayOf("#0D0F12", "#171A20", "#252A33"),
    "Carbon Red" to arrayOf("#0E0A0B", "#1C1315", "#322024"),
    "Ocean" to arrayOf("#06121C", "#0C2233", "#143750"),
    "Forest" to arrayOf("#08120D", "#11231A", "#1B3828"))

val NEON = linkedMapOf("Neon Blue" to 0xFF00B7FF.toInt(), "Neon Pink" to 0xFFFF2D95.toInt(),
    "Neon Green" to 0xFF39FF14.toInt(), "Purple" to 0xFFB14CFF.toInt(), "Amber" to 0xFFFFB300.toInt(),
    "Red" to 0xFFFF1744.toInt(), "White" to 0xFFFFFFFF.toInt())

fun MainActivity.speedoMenu() {
    val items = arrayOf("Gauge colour", "Live speed colour", "Shortcut icons", "Floating Home button")
    AlertDialog.Builder(this).setTitle("Speedometer, icons & Home").setItems(items) { _, i ->
        when (i) {
            0 -> choose("gauge", listOf("Rainbow") + NEON.keys)
            1 -> choose("digits", listOf("By speed") + NEON.keys)
            2 -> choose("icons", listOf("Colour set", "App's own"))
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

val REMINDERS = listOf("Insurance", "PUC", "Service")

fun MainActivity.msg(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun MainActivity.welcome() {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val g = if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening"
    msg("$g! " + prefs.getString("welcome", "Welcome to your Ciaz. Drive safe."))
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
    AlertDialog.Builder(this).setTitle("Style & car tools").setItems(items) { _, i ->
        when (i) {
            0 -> choose("palette", THEMES.keys.toList())
            1 -> ask("Accent colour", listOf("#RRGGBB (blank = preset)"), listOf(prefs.getString("hex", "")!!)) {
                if (it[0].isEmpty() || it[0].matches(Regex("#[0-9a-fA-F]{6}"))) put("hex", it[0]) else msg("Use #RRGGBB")
            }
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
