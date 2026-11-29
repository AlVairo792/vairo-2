package com.juli.mlcall

/** Keputusan makro ala shotcaller, berdasarkan waktu game + skor kill dari HUD. */
class DecisionEngine {
    private val fired = HashSet<String>()
    private var lastAt = 0L
    private var lastSec = -1
    private var my = -1
    private var en = -1
    private var snapSec = 0
    private var mySnap = 0
    private var enSnap = 0
    private var lastMapSec = 0
    private var mapIdx = 0
    private var lastGoldSec = -999

    private val phases = listOf(
        Triple("P5", 5, "Early game. Fokus farm lane dan jungle, jangan duel tanpa support"),
        Triple("P240", 240, "Menit empat. Turret luar mulai bisa dipukul, rotasi bantu lane yang menang"),
        Triple("P420", 420, "Persiapan lord. Dorong lane, lalu kumpul bersama"),
        Triple("P600", 600, "Mid game. Jalan berlima, hindari farm sendirian"),
        Triple("P900", 900, "Late game. Satu kematian bisa kalah, jaga posisi dan tunggu ult siap"),
    )
    private val mapTips = listOf(
        "Cek minimap. Ada musuh yang hilang",
        "Cek minimap. Di mana jungler musuh",
        "Cek minimap. Lane mana yang sudah dorong",
        "Cek minimap. Posisi tim sudah rapat",
    )

    fun diff(): Int? = if (my < 0) null else my - en

    /** Tambahan saran saat call objektif, tergantung selisih kill. */
    fun objectiveAdvice(): String? = when (val d = diff()) {
        null -> null
        else -> when {
            d >= Config.LEAD_DIFF -> "Unggul, kontes dan ambil"
            d <= -Config.LEAD_DIFF -> "Tertinggal, jangan paksa kontes, jaga turret"
            else -> null
        }
    }

    fun feed(sec: Int, a: Int?, b: Int?, now: Long): String? {
        if (lastSec >= 0 && sec < lastSec - 30) {
            fired.clear(); my = -1; en = -1; snapSec = 0; mySnap = 0; enSnap = 0; lastMapSec = 0; lastGoldSec = -999
        }
        lastSec = sec

        if (a != null && b != null) {
            val m = if (Config.MY_TEAM_LEFT) a else b
            val e = if (Config.MY_TEAM_LEFT) b else a
            val sane = m in 0..99 && e in 0..99 &&
                (my < 0 || (m >= my && e >= en && m - my <= 5 && e - en <= 5))
            if (sane) { my = m; en = e }
        }

        if (now - lastAt < Config.DECISION_COOLDOWN_MS) return null
        val c = pick(sec) ?: return null
        lastAt = now
        return c
    }

    private fun pick(sec: Int): String? {
        // 1) Fase game
        phases.firstOrNull { (k, t, _) -> k !in fired && sec >= t && sec - t <= 6 }?.let {
            fired += it.first; return it.third
        }
        val d = diff()
        // 2) Momentum: 2+ kill dalam ~20 detik
        if (my >= 0 && sec - snapSec >= 20) {
            val gain = my - mySnap
            val loss = en - enSnap
            snapSec = sec; mySnap = my; enSnap = en
            if (gain >= 2 && gain > loss) return "Momentum kita. Manfaatkan, ambil objektif atau turret terdekat sekarang"
            if (loss >= 2 && loss > gain) return "Kita kehilangan momentum. Mundur, regroup, jangan lanjut fight"
        }
        // 3) Keputusan berdasarkan selisih kill, diulang tiap 90 detik selama kondisi bertahan
        if (d != null && sec >= 90) {
            val b = sec / 90
            if (d >= Config.LEAD_DIFF && "L$b" !in fired) {
                fired += "L$b"; return "Unggul kill. Dorong turret dan jangan kasih musuh waktu farm"
            }
            if (d <= -Config.LEAD_DIFF && "B$b" !in fired) {
                fired += "B$b"; return "Tertinggal kill. Bertahan, farm aman, hindari fight terbuka, tunggu ult dan jungler"
            }
        }
        // 4) Pengingat map awareness
        if (sec >= 30 && sec - lastMapSec >= Config.MAP_TIP_EVERY) {
            lastMapSec = sec
            return mapTips[mapIdx++ % mapTips.size]
        }
        return null
    }

    /** Saran berdasarkan gold pribadi. */
    fun feedGold(sec: Int, gold: Int?, now: Long): String? {
        if (gold == null || gold !in 0..30000) return null
        if (now - lastAt < Config.DECISION_COOLDOWN_MS) return null
        if (gold >= Config.BACK_GOLD && sec - lastGoldSec >= Config.GOLD_CALL_EVERY) {
            lastGoldSec = sec
            lastAt = now
            return if (gold >= 3000) "Gold $gold menumpuk. Segera recall dan beli item, jangan masuk fight dulu"
                   else "Gold $gold. Kalau aman, recall dan beli item sebelum fight berikutnya"
        }
        return null
    }
}
