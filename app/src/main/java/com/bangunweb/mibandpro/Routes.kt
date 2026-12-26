package com.bangunweb.mibandpro

import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class NavStep(val instruction: String, val lat: Double, val lon: Double, val distanceM: Double = 0.0)
data class GeoResult(val name: String, val lat: Double, val lon: Double)
data class RouteResult(
    val points: List<GeoPoint>,
    val steps: List<NavStep>,
    val distanceM: Double,
    val durationSec: Double
)

object Routes {
    private const val UA = "MiBandPro/1.0 (Android; OpenStreetMap navigation companion)"

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "application/json")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream ?: conn.inputStream)).use { it.readText() }
        conn.disconnect()
        if (code !in 200..299) throw RuntimeException("HTTP $code")
        return text
    }

    fun search(query: String): List<GeoResult> {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=json&limit=5&addressdetails=0&q=$q"
        val arr = org.json.JSONArray(get(url))
        val out = mutableListOf<GeoResult>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                GeoResult(
                    name = o.optString("display_name"),
                    lat = o.getDouble("lat"),
                    lon = o.getDouble("lon")
                )
            )
        }
        return out
    }

    fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, mode: String): RouteResult {
        val base = when (mode) {
            "Sepeda" -> "https://routing.openstreetmap.de/routed-bike/route/v1/driving"
            "Jalan" -> "https://routing.openstreetmap.de/routed-foot/route/v1/driving"
            else -> "https://router.project-osrm.org/route/v1/driving"
        }
        val coords = String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f", fromLon, fromLat, toLon, toLat)
        val url = "$base/$coords?overview=full&geometries=geojson&steps=true&alternatives=false"
        val root = JSONObject(get(url))
        if (root.optString("code") != "Ok") throw RuntimeException("Rute tidak ditemukan")
        val route = root.getJSONArray("routes").getJSONObject(0)
        val distance = route.getDouble("distance")
        val duration = route.getDouble("duration")

        val points = mutableListOf<GeoPoint>()
        val geom = route.getJSONObject("geometry").getJSONArray("coordinates")
        for (i in 0 until geom.length()) {
            val c = geom.getJSONArray(i)
            points.add(GeoPoint(c.getDouble(1), c.getDouble(0)))
        }

        val steps = mutableListOf<NavStep>()
        val legs = route.getJSONArray("legs")
        for (l in 0 until legs.length()) {
            val st = legs.getJSONObject(l).getJSONArray("steps")
            for (i in 0 until st.length()) {
                val s = st.getJSONObject(i)
                val man = s.getJSONObject("maneuver")
                val loc = man.getJSONArray("location")
                val lat = loc.getDouble(1)
                val lon = loc.getDouble(0)
                val name = s.optString("name", "")
                val ref = s.optString("ref", "")
                val road = if (name.isNotBlank()) name else ref
                val type = man.optString("type", "turn")
                val modifier = man.optString("modifier", "")
                val stepDist = s.optDouble("distance", 0.0)
                steps.add(NavStep(instruction(type, modifier, road), lat, lon, stepDist))
            }
        }
        return RouteResult(points, steps, distance, duration)
    }

    fun dirFor(instruction: String): String {
        val s = instruction.lowercase(Locale.ROOT)
        return when {
            s.contains("tiba") -> "arrive"
            s.contains("putar balik") -> "uturn"
            s.contains("bundaran") -> "roundabout"
            s.contains("tajam kiri") -> "sharp_left"
            s.contains("tajam kanan") -> "sharp_right"
            (s.contains("agak") || s.contains("sedikit")) && s.contains("kiri") -> "slight_left"
            (s.contains("agak") || s.contains("sedikit")) && s.contains("kanan") -> "slight_right"
            s.contains("kiri") -> "left"
            s.contains("kanan") -> "right"
            else -> "straight"
        }
    }

    fun arrowFor(instruction: String): String {
        val s = instruction.lowercase(Locale.ROOT)
        return when {
            s.contains("kiri") && (s.contains("agak") || s.contains("sedikit")) -> "↖"
            s.contains("kanan") && (s.contains("agak") || s.contains("sedikit")) -> "↗"
            s.contains("kiri") -> "↰"
            s.contains("kanan") -> "↱"
            s.contains("putar balik") -> "↶"
            s.contains("bundaran") -> "⟳"
            s.contains("tiba") -> "⚑"
            else -> "↑"
        }
    }

    private fun instruction(type: String, modifier: String, road: String): String {
        val to = if (road.isNotBlank()) " ke $road" else ""
        val dir = when (modifier) {
            "left" -> "kiri"
            "right" -> "kanan"
            "sharp left" -> "tajam kiri"
            "sharp right" -> "tajam kanan"
            "slight left" -> "agak kiri"
            "slight right" -> "agak kanan"
            "uturn" -> "putar balik"
            "straight" -> "lurus"
            else -> ""
        }
        return when (type) {
            "depart" -> "Mulai perjalanan" + (if (road.isNotBlank()) " di $road" else "")
            "arrive" -> "Tiba di tujuan"
            "roundabout", "rotary" -> "Masuk bundaran" + (if (dir.isNotBlank()) " lalu ambil arah $dir" else "") + to
            "exit roundabout", "exit rotary" -> "Keluar bundaran" + to
            "merge" -> "Gabung ke jalan" + to
            "on ramp" -> "Masuk jalan tol" + to
            "off ramp" -> "Keluar jalan tol" + to
            "fork" -> "Ambil jalur $dir" + to
            "end of road" -> "Di ujung jalan belok $dir" + to
            "continue", "new name", "use lane", "notification" -> "Lanjut lurus" + to
            "turn" -> if (dir.isNotBlank() && dir != "lurus") "Belok $dir" + to else "Lurus" + to
            "straight" -> "Lurus" + to
            else -> if (dir.isNotBlank() && dir != "lurus") "Belok $dir" + to else "Lanjut lurus" + to
        }
    }
}
