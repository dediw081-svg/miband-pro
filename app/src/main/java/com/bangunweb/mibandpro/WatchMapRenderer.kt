package com.bangunweb.mibandpro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * Menggambar peta (ubin OpenStreetMap + garis rute + posisi) menjadi JPEG 192x490
 * di thread latar. Ubin diambil dari cache peta offline osmdroid lebih dulu,
 * lalu dari internet bila belum tersedia.
 */
class WatchMapRenderer {
    private val tileMemory = LruCache<Long, Bitmap>(48)
    private val tileMisses = LruCache<Long, Long>(96)
    private val tilePool = Executors.newFixedThreadPool(4)
    private val cacheWriter: SqlTileWriter? by lazy {
        try {
            SqlTileWriter()
        } catch (e: Throwable) {
            null
        }
    }

    private val background = Paint().apply { color = Color.parseColor("#E9E7E1") }
    private val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val casing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 11f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1565C0")
        style = Paint.Style.STROKE
        strokeWidth = 6.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val mePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E88E5")
        style = Paint.Style.FILL
    }
    private val destPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E53935")
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val rect = RectF()

    private data class TileRef(val idx: Long, val sx: Float, val sy: Float)

    fun render(state: NavUiState): ByteArray? {
        val w = 192
        val h = 490
        val hasFix = state.lat != 0.0 || state.lon != 0.0
        if (!hasFix) return null
        val centerLat = state.lat
        val centerLon = state.lon
        val zoom = 16
        val n = 1 shl zoom
        val left = tileX(centerLon, n) * 256.0 - w / 2.0
        val top = tileY(centerLat, n) * 256.0 - h / 2.0

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), background)

        val refs = ArrayList<TileRef>(8)
        val seen = HashSet<Long>()
        val tx0 = floor(left / 256.0).toInt()
        val tx1 = floor((left + w) / 256.0).toInt()
        val ty0 = floor(top / 256.0).toInt()
        val ty1 = floor((top + h) / 256.0).toInt()
        for (ty in ty0..ty1) {
            if (ty < 0 || ty >= n) continue
            for (tx in tx0..tx1) {
                val wx = ((tx % n) + n) % n
                val idx = try {
                    MapTileIndex.getTileIndex(zoom, wx, ty)
                } catch (e: Throwable) {
                    continue
                }
                if (!seen.add(idx)) continue
                refs.add(
                    TileRef(
                        idx,
                        (tx * 256.0 - left).toFloat(),
                        (ty * 256.0 - top).toFloat()
                    )
                )
            }
        }

        // Ubin dari memori / cache offline lebih dulu, sisanya diunduh bersamaan.
        val ready = HashMap<Long, Bitmap>()
        val needNet = ArrayList<TileRef>()
        val now = System.currentTimeMillis()
        for (r in refs) {
            val mem = tileMemory.get(r.idx)
            if (mem != null) {
                ready[r.idx] = mem
                continue
            }
            val cached = readCache(r.idx)
            if (cached != null) {
                tileMemory.put(r.idx, cached)
                ready[r.idx] = cached
                continue
            }
            val missAt = tileMisses.get(r.idx)
            if (missAt == null || now - missAt > 30000L) needNet.add(r)
        }
        if (needNet.isNotEmpty()) {
            val futures = needNet.map { r -> Pair(r.idx, tilePool.submit(Callable { fetchTile(r.idx) })) }
            val waitUntil = System.currentTimeMillis() + 2200L
            for ((idx, f) in futures) {
                val remain = waitUntil - System.currentTimeMillis()
                val tile = if (remain > 0) {
                    try {
                        f.get(remain, TimeUnit.MILLISECONDS)
                    } catch (e: Throwable) {
                        null
                    }
                } else null
                if (tile != null) {
                    tileMemory.put(idx, tile)
                    ready[idx] = tile
                } else {
                    f.cancel(true)
                    tileMisses.put(idx, System.currentTimeMillis())
                }
            }
        }
        for (r in refs) {
            val tile = ready[r.idx] ?: continue
            rect.set(r.sx, r.sy, r.sx + 256f, r.sy + 256f)
            try {
                canvas.drawBitmap(tile, null, rect, tilePaint)
            } catch (e: Throwable) {
                // abaikan ubin rusak
            }
        }

        // Garis rute
        val pts = state.points
        if (pts.size > 1) {
            path.reset()
            var started = false
            for (p in pts) {
                val sx = (tileX(p.second, n) * 256.0 - left).toFloat()
                val sy = (tileY(p.first, n) * 256.0 - top).toFloat()
                if (!started) {
                    path.moveTo(sx, sy)
                    started = true
                } else {
                    path.lineTo(sx, sy)
                }
            }
            try {
                canvas.drawPath(path, casing)
                canvas.drawPath(path, routePaint)
            } catch (e: Throwable) {
                // abaikan
            }
            // Tujuan
            val last = pts.last()
            val dx = (tileX(last.second, n) * 256.0 - left).toFloat()
            val dy = (tileY(last.first, n) * 256.0 - top).toFloat()
            if (dx > -20f && dx < w + 20f && dy > -20f && dy < h + 20f) {
                canvas.drawCircle(dx, dy, 9f, haloPaint)
                canvas.drawCircle(dx, dy, 6f, destPaint)
            }
        }

        // Posisi saya
        val mx = (tileX(centerLon, n) * 256.0 - left).toFloat()
        val my = (tileY(centerLat, n) * 256.0 - top).toFloat()
        canvas.drawCircle(mx, my, 14f, haloPaint)
        canvas.drawCircle(mx, my, 9.5f, mePaint)
        canvas.drawCircle(mx, my, 3.5f, haloPaint)

        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 62, out)
            out.toByteArray()
        } catch (e: Throwable) {
            null
        } finally {
            try {
                bmp.recycle()
            } catch (e: Throwable) {
                // abaikan
            }
        }
    }

    private fun readCache(idx: Long): Bitmap? {
        val writer = cacheWriter ?: return null
        return try {
            val d = writer.loadTile(TileSourceFactory.MAPNIK, idx)
            when {
                d is BitmapDrawable -> d.bitmap
                d != null -> {
                    val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                    val c = Canvas(b)
                    d.setBounds(0, 0, 256, 256)
                    d.draw(c)
                    b
                }
                else -> null
            }
        } catch (e: Throwable) {
            null
        }
    }

    private fun fetchTile(idx: Long): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            val url = TileSourceFactory.MAPNIK.getTileURLString(idx)
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 1500
                readTimeout = 1800
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MiBandPro/1.2 (com.bangunweb.mibandpro)")
            }
            if (conn.responseCode != 200) return null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (e: Throwable) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (e: Throwable) {
                // abaikan
            }
        }
    }

    private fun tileX(lon: Double, n: Int): Double = (lon + 180.0) / 360.0 * n

    private fun tileY(lat: Double, n: Int): Double {
        val clamped = lat.coerceIn(-85.0511, 85.0511)
        val rad = Math.toRadians(clamped)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / Math.PI) / 2.0 * n
    }
}
