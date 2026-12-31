package com.nunay.jrscan

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val REPO = "ricramercado-sudo/JR-Scan"
const val APK_URL = "https://github.com/$REPO/releases/latest/download/JR-Scan.apk"

/* Único uso de internet: leer el número de la última versión publicada.
   La etiqueta es "v2.2-N" y la app compilada lleva versionCode = 100 + N.
   Sin conexión o ante cualquier fallo devuelve false. */
fun hasUpdate(c: Context): Boolean = try {
    val con = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
    try {
        con.connectTimeout = 5000
        con.readTimeout = 5000
        con.setRequestProperty("Accept", "application/vnd.github+json")
        con.setRequestProperty("User-Agent", "JRScan")
        val json = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        val latest = 100 + json.getString("tag_name").substringAfterLast('-').toInt()
        @Suppress("DEPRECATION")
        val installed = c.packageManager.getPackageInfo(c.packageName, 0).versionCode
        latest > installed
    } finally { con.disconnect() }
} catch (_: Exception) { false }
