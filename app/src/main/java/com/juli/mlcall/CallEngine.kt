package com.juli.mlcall

/** Mesin aturan murni: input detik game, output teks call (atau null). */
class CallEngine {
    private val fired = HashSet<String>()
    private var lastSec = -1
    private var lastCallAt = 0L

    private fun schedule(first: Int, respawn: Int): List<Int> =
        generateSequence(first) { it + respawn }
            .takeWhile { it <= Config.MAX_GAME_SECONDS }.toList()

    fun onGameTime(sec: Int, nowMs: Long): String? {
        // Jam game mundur jauh = match baru
        if (lastSec >= 0 && sec < lastSec - 30) fired.clear()
        lastSec = sec

        val events = ArrayList<Triple<String, Int, String>>() // key, waktu, teks
        for (t in schedule(Config.TURTLE_FIRST, Config.TURTLE_RESPAWN)) {
            events += Triple("T$t-pre", t - Config.WARN_BEFORE, "Turtle ${Config.WARN_BEFORE} detik lagi, kumpul di river")
            events += Triple("T$t-now", t, "Turtle sudah spawn")
        }
        for (t in schedule(Config.LORD_FIRST, Config.LORD_RESPAWN)) {
            events += Triple("L$t-pre", t - Config.WARN_BEFORE, "Lord ${Config.WARN_BEFORE} detik lagi, siapkan push")
            events += Triple("L$t-now", t, "Lord sudah spawn")
        }

        // Ambil event yang waktunya sudah lewat <= 5 detik dan belum diucapkan
        val due = events
            .filter { (k, t, _) -> k !in fired && sec >= t && sec - t <= 5 }
            .minByOrNull { it.second } ?: return null

        if (nowMs - lastCallAt < Config.CALL_COOLDOWN_MS) return null
        fired += due.first
        lastCallAt = nowMs
        return due.third
    }
}
