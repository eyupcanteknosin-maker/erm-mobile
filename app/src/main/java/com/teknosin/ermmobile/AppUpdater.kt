package com.teknosin.ermmobile

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.io.IOException

class AppUpdater(private val activity: Activity, private val installedVersion: Int) {
    private val executor = Executors.newSingleThreadExecutor()
    private val api = "https://api.github.com/repos/eyupcanteknosin-maker/erm-mobile/releases/latest"

    fun check(manual: Boolean, onChecking: (Boolean) -> Unit) {
        onChecking(true)
        executor.execute {
            try {
                val c = URL(api).openConnection() as HttpURLConnection
                c.connectTimeout = 12000
                c.readTimeout = 12000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "ERM-Mobile")
                if (c.responseCode !in 200..299) throw IOException("GitHub HTTP " + c.responseCode)
                val release = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                c.disconnect()
                val tag = release.optString("tag_name").removePrefix("v")
                val code = tag.toIntOrNull() ?: tag.substringBefore(".").toIntOrNull() ?: 1
                var apk: String? = null
                val assets = release.optJSONArray("assets")
                if (assets != null) for (i in 0 until assets.length()) {
                    val item = assets.getJSONObject(i)
                    if (item.optString("name") == "ERM-Mobile.apk") apk = item.optString("browser_download_url")
                }
                activity.runOnUiThread {
                    onChecking(false)
                    if (code > installedVersion && !apk.isNullOrBlank()) {
                        android.app.AlertDialog.Builder(activity)
                            .setTitle("Güncelleme mevcut")
                            .setMessage("Yeni ERM Mobile sürümü bulundu. İndirip kurmak ister misiniz?")
                            .setNegativeButton("Daha sonra", null)
                            .setPositiveButton("Güncelle") { _, _ -> download(apk!!) }
                            .show()
                    } else if (manual) Toast.makeText(activity, "Uygulama güncel.", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    onChecking(false)
                    if (manual) Toast.makeText(activity, "Güncelleme kontrol edilemedi: " + (e.message ?: "Bağlantı hatası"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun download(url: String) {
        val file = File(activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ERM-Mobile.apk")
        if (file.exists()) file.delete()
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("ERM Mobile güncellemesi")
            .setDescription("Yeni sürüm indiriliyor")
            .setMimeType("application/vnd.android.package-archive")
            .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "ERM-Mobile.apk")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        val id = (activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        activity.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != id) return
                try {
                    activity.unregisterReceiver(this)
                    val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
                    if (android.os.Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                        activity.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.packageName)))
                        Toast.makeText(activity, "Bilinmeyen uygulama yükleme iznini verip APK'yı bildiriminizden açın.", Toast.LENGTH_LONG).show()
                    } else {
                        activity.startActivity(Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                } catch (_: Exception) {
                    Toast.makeText(activity, "APK yükleme ekranı açılamadı.", Toast.LENGTH_LONG).show()
                }
            }
        }, android.content.IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        Toast.makeText(activity, "Güncelleme indiriliyor…", Toast.LENGTH_LONG).show()
    }

    fun close() { executor.shutdownNow() }
}
