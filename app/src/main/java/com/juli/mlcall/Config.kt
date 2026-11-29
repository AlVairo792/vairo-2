package com.juli.mlcall

/** Semua angka yang mungkin berubah per patch ada di sini. CEK ULANG di game. */
object Config {
    // Wilayah timer game (fraksi layar landscape): kiri, atas, kanan, bawah
    const val TIMER_L = 0.36f
    const val TIMER_T = 0.00f
    const val TIMER_R = 0.64f
    const val TIMER_B = 0.12f

    // Jadwal objektif (detik game). Sesuaikan dengan patch terbaru.
    const val TURTLE_FIRST = 120 // ubah ke 30 untuk tes cepat
    const val TURTLE_RESPAWN = 180
    const val LORD_FIRST = 480
    const val LORD_RESPAWN = 240

    const val WARN_BEFORE = 20      // call sebelum spawn
    const val CALL_COOLDOWN_MS = 8000L
    const val SCAN_INTERVAL_MS = 1000L
    const val MAX_GAME_SECONDS = 60 * 40

    // Keputusan
    const val MY_TEAM_LEFT = true     // true jika skor timmu ada di sisi kiri HUD
    const val LEAD_DIFF = 4           // selisih kill untuk dianggap unggul/tertinggal
    const val DECISION_COOLDOWN_MS = 12000L
    const val MAP_TIP_EVERY = 25      // detik game antar pengingat minimap

    // Gold (gold pribadi, pojok kanan bawah). Sesuaikan dengan layarmu.
    const val GOLD_L = 0.84f
    const val GOLD_T = 0.80f
    const val GOLD_R = 0.97f
    const val GOLD_B = 0.97f
    const val BACK_GOLD = 1800        // gold untuk disarankan recall + beli item
    const val GOLD_CALL_EVERY = 60    // detik game antar call gold

    // Minimap (pojok kiri atas) untuk pelacak jungler musuh
    const val MINI_L = 0.00f
    const val MINI_T = 0.00f
    const val MINI_R = 0.20f
    const val MINI_B = 0.38f
    const val CALIBRATE = false       // true = overlay menampilkan koordinat musuh yang terlihat
    const val ME_BOTTOM_LEFT = true   // true jika basemu di kiri-bawah minimap
    // Titik buff musuh (0..1 di minimap, untuk ME_BOTTOM_LEFT = true). WAJIB DIKALIBRASI.
    const val ENEMY_RED_X = 0.62f
    const val ENEMY_RED_Y = 0.30f
    const val ENEMY_BLUE_X = 0.80f
    const val ENEMY_BLUE_Y = 0.50f
    const val ZONE_RADIUS = 0.10f
    const val GANK_LANE_RED = "bawah"
    const val GANK_LANE_BLUE = "atas"
    const val SCOUT_START = 15
    const val SCOUT_END = 150
    // Ambang warna ring hero musuh (merah)
    const val RED_MIN = 200
    const val RG_MAX = 90
    const val BLOB_MIN_PIXELS = 8
}
