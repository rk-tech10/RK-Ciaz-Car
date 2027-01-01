package com.rk.ciazlauncher

import android.app.*
import android.content.Intent
import android.location.*
import android.os.*

class TripService : Service(), LocationListener {
    private var last: Location? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val b = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("trip", "Trip", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "trip")
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        startForeground(1, b.setContentTitle("Trip running").setSmallIcon(R.drawable.ic_car).build())
        try {
            (getSystemService(LOCATION_SERVICE) as LocationManager)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this)
        } catch (e: Exception) { stopSelf() }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(l: Location) {
        if (l.accuracy > 30) return
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val prev = last
        last = l
        if (prev == null || l.speed < 1f) return
        val ms = (l.time - prev.time).coerceIn(0, 10000)
        p.edit().putFloat("t_dist", p.getFloat("t_dist", 0f) + prev.distanceTo(l))
            .putLong("t_time", p.getLong("t_time", 0) + ms)
            .putFloat("t_max", maxOf(p.getFloat("t_max", 0f), l.speed * 3.6f)).apply()
    }

    override fun onDestroy() {
        (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        super.onDestroy()
    }
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}
    @Deprecated("Needed below API 29")
    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
}
