package com.juli.mlcall

import android.graphics.Bitmap
import kotlin.math.hypot

/**
 * Pelacak sederhana berbasis warna: mencari ring merah (hero musuh) di minimap.
 * Minimap hanya menampilkan musuh yang terlihat (ada vision), jadi estimasi jungler
 * baru muncul saat jungler musuh pertama kali terlihat.
 */
class MinimapScout {
    private val grid = 96
    private var baseline = listOf<Pair<Float, Float>>()
    private var done = false
    private var lastSec = -1
    private var lastCalibAt = -100

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>) =
        hypot(a.first - b.first, a.second - b.second)

    private fun zone(x: Float, y: Float): Pair<Float, Float> =
        if (Config.ME_BOTTOM_LEFT) x to y else (1f - x) to (1f - y)

    fun analyze(mini: Bitmap, sec: Int): String? {
        if (lastSec >= 0 && sec < lastSec - 30) { done = false; baseline = emptyList() }
        lastSec = sec

        val blobs = findBlobs(Bitmap.createScaledBitmap(mini, grid, grid, true))
        if (sec <= 6) { baseline = blobs; return null }          // snapshot objek statis (turret, dll.)
        if (done || sec !in Config.SCOUT_START..Config.SCOUT_END) return null

        val fresh = blobs.filter { b -> baseline.none { dist(it, b) < 0.06f } }
        if (fresh.isEmpty()) return null

        if (Config.CALIBRATE) {
            if (sec - lastCalibAt < 5) return null
            lastCalibAt = sec
            val b = fresh.first()
            return "Musuh terlihat di x=%.2f y=%.2f".format(b.first, b.second)
        }

        val red = zone(Config.ENEMY_RED_X, Config.ENEMY_RED_Y)
        val blue = zone(Config.ENEMY_BLUE_X, Config.ENEMY_BLUE_Y)
        var bestRed = Float.MAX_VALUE
        var bestBlue = Float.MAX_VALUE
        for (b in fresh) {
            bestRed = minOf(bestRed, dist(b, red).toFloat())
            bestBlue = minOf(bestBlue, dist(b, blue).toFloat())
        }
        val nearRed = bestRed < Config.ZONE_RADIUS
        val nearBlue = bestBlue < Config.ZONE_RADIUS
        if (!nearRed && !nearBlue) return null
        done = true
        return if (nearRed && (!nearBlue || bestRed <= bestBlue))
            "Jungler musuh terlihat dekat red buff. Kemungkinan start red, waspada gank pertama ke lane ${Config.GANK_LANE_RED}"
        else
            "Jungler musuh terlihat dekat blue buff. Kemungkinan start blue, waspada gank pertama ke lane ${Config.GANK_LANE_BLUE}"
    }

    private fun findBlobs(bmp: Bitmap): List<Pair<Float, Float>> {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val mask = BooleanArray(w * h) { i ->
            val c = px[i]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            r > Config.RED_MIN && g < Config.RG_MAX && b < Config.RG_MAX
        }
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<Pair<Float, Float>>()
        for (i in mask.indices) {
            if (!mask[i] || seen[i]) continue
            var sp = 0
            stack[sp++] = i; seen[i] = true
            var minX = w; var maxX = 0; var minY = h; var maxY = 0
            var n = 0; var sx = 0L; var sy = 0L
            while (sp > 0) {
                val j = stack[--sp]
                val x = j % w; val y = j / w
                n++; sx += x; sy += y
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (x > 0 && mask[j - 1] && !seen[j - 1]) { seen[j - 1] = true; stack[sp++] = j - 1 }
                if (x < w - 1 && mask[j + 1] && !seen[j + 1]) { seen[j + 1] = true; stack[sp++] = j + 1 }
                if (y > 0 && mask[j - w] && !seen[j - w]) { seen[j - w] = true; stack[sp++] = j - w }
                if (y < h - 1 && mask[j + w] && !seen[j + w]) { seen[j + w] = true; stack[sp++] = j + w }
            }
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (bw in 4..18 && bh in 4..18 && n >= Config.BLOB_MIN_PIXELS)
                out += (sx.toFloat() / n / w) to (sy.toFloat() / n / h)
        }
        return out
    }
}
