package com.gtaviradio.subtitles.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

data class PoliceAgencyInfo(
    val logoAsset: String,
    val nameZh: String,
    val nameEn: String
)

data class StationVisualInfo(
    val logoAsset: String?,
    val titleZh: String,
    val titleEn: String,
    val glowTop: Color,
    val glowBottom: Color,
    val isSquareArtwork: Boolean = false
)

/**
 * 电台台标、各地警徽、执法机构词表（1,332 条 Muse v3.1 词表）与说话人中文映射中心。
 * 素材源自开源项目 PandaQ1996/ViceRadio (GPL-3.0)。
 */
object StationMediaCatalog {
    val defaultPoliceAgency = PoliceAgencyInfo(
        logoAsset = "vice-city-police",
        nameZh = "罪恶城警局",
        nameEn = "Vice City Police Department"
    )

    val allAgencies: List<PoliceAgencyInfo> = listOf(
        defaultPoliceAgency,
        PoliceAgencyInfo("vice-beach-police", "罪恶海滩警局", "Vice Beach Police Department"),
        PoliceAgencyInfo("vice-dale-police", "罪恶戴尔警局", "Vice-Dale Police Department"),
        PoliceAgencyInfo("hamlet-police", "哈姆雷特警局", "Hamlet City Police Department"),
        PoliceAgencyInfo("belville-police", "贝尔维尔警局", "Belville Police Department"),
        PoliceAgencyInfo("capri-police", "卡普里警局", "Capri Police Department"),
        PoliceAgencyInfo("key-lento-police", "伦托礁警局", "Key Lento Police Department"),
        PoliceAgencyInfo("watson-bay-police", "沃森湾警局", "Watson Bay Police Department"),
        PoliceAgencyInfo("port-gellhorn-police", "盖尔霍恩港警局", "Port Gellhorn Police Department"),
        PoliceAgencyInfo("ambrosia-police", "安柏西亚警局", "Ambrosia Police Department"),
        PoliceAgencyInfo("waning-sands-police", "残月沙滩警局", "Waning Sands Police Department"),
        PoliceAgencyInfo("leonard-county-sheriff", "伦纳德县警长办公室", "Leonard County Sheriff"),
        PoliceAgencyInfo("mariana-county-sheriff", "玛丽安娜县警长办公室", "Mariana County Sheriff"),
        PoliceAgencyInfo("lummox-county-sheriff", "拉莫克斯县警长办公室", "Lummox County Sheriff"),
        PoliceAgencyInfo("leonida-highway-patrol", "雷奥奈达州警", "Leonida Highway Patrol"),
        PoliceAgencyInfo("leonida-corrections", "雷奥奈达惩教署", "Leonida Department of Corrections"),
        PoliceAgencyInfo("national-coast-guard", "国家海岸警卫队", "National Coast Guard"),
        PoliceAgencyInfo("fib", "联邦调查局", "FIB"),
        PoliceAgencyInfo("noose", "国家安全执法办公室", "NOOSE")
    )

    private val agencyByLogo = allAgencies.associateBy { it.logoAsset }

    private val squareArtworks = setOf(
        "the-vault-radio", "drunk-kings", "final-act",
        "fuck-marry-murder", "the-safe-trap",
        "the-sniper-of-la-perle", "vice-city-true-stories"
    )

    private val stationZhNames = mapOf(
        "afrobank fm" to "非洲乐行 FM",
        "back country radio" to "乡村民谣电台",
        "circoloco records radio" to "Circoloco Records 电台",
        "cocoteo fm" to "高傲 FM",
        "dirty south classics" to "脏南经典",
        "emotion 98.3" to "情感 98.3",
        "flash fm" to "闪电电台",
        "gloriana blues radio" to "葛洛丽亚纳蓝调电台",
        "honey fm" to "大宝贝 FM",
        "kaleidoscope fm" to "万花筒 FM",
        "leonida jazz radio" to "雷奥奈达爵士电台",
        "radio la ola" to "热浪电台",
        "radio on-u" to "皆您电台",
        "stockyard fm" to "大围栏 FM",
        "symphony fm" to "交响乐 FM",
        "the chamber 106.6" to "步室 106.6",
        "the vault radio" to "藏金窟电台",
        "v-rock" to "V 摇滚",
        "vice city fm" to "罪恶城 FM",
        "vice city rap radio" to "VCRR",
        "worldwide fm" to "全球 FM",
        "the wipe talk radio" to "卸妆",
        "wktt talk radio" to "洞若观火",
        "ask dr. nita" to "妮塔医生问诊",
        "drunk kings" to "国王饮酒游戏",
        "el otro lado" to "彼岸",
        "final act" to "终结之篇",
        "fuck, marry, murder" to "操、婚、杀",
        "hit the bricks" to "铁砖秀",
        "liquid city" to "“滑溜”视界",
        "she got assets" to "婀娜多“资”",
        "the richard bastion show" to "理查德·巴斯汀秀",
        "the safe trap" to "安全陷阱",
        "the sniper of la perle" to "拉佩尔狙击手",
        "vice city true stories" to "罪恶城真实故事",
        "the wipe" to "卸妆",
        "wktt" to "洞若观火",
        "vcrr" to "VCRR",
        "circoloco" to "Circoloco Records 电台",
        "the chamber" to "步室 106.6",
        "emotion" to "情感 98.3"
    )

    private val logoKeywords: List<Pair<String, String>> = listOf(
        "afrobank" to "afrobank-fm",
        "back country" to "back-country-radio",
        "circoloco" to "circoloco-records-radio",
        "cocoteo" to "cocoteo-fm",
        "dirty south" to "dirty-south-classics",
        "drunk kings" to "drunk-kings",
        "emotion" to "emotion-98-3",
        "final act" to "final-act",
        "flash" to "flash-fm",
        "fuck, marry" to "fuck-marry-murder",
        "gloriana" to "gloriana-blues-radio",
        "honey" to "honey-fm",
        "kaleidoscope" to "kaleidoscope-fm",
        "leonida jazz" to "leonida-jazz-radio",
        "liquid city" to "liquid-city",
        "la ola" to "radio-la-ola",
        "on-u" to "radio-on-u",
        "stockyard" to "stockyard-fm",
        "symphony" to "symphony-fm",
        "chamber" to "the-chamber-106-6",
        "safe trap" to "the-safe-trap",
        "sniper of la perle" to "the-sniper-of-la-perle",
        "vault" to "the-vault-radio",
        "the wipe" to "the-wipe",
        "ask dr. nita" to "the-wipe",
        "el otro lado" to "the-wipe",
        "she got assets" to "the-wipe",
        "thrillbilly" to "thrillbilly-mud-club-radio",
        "v-rock" to "v-rock",
        "vice city rap" to "vcrr",
        "vcrr" to "vcrr",
        "vice city true stories" to "vice-city-true-stories",
        "vice city fm" to "vice-city-fm",
        "wktt" to "wktt",
        "hit the bricks" to "wktt",
        "richard bastion" to "wktt",
        "worldwide" to "worldwide-fm"
    )

    /** 各电台/警徽的深色微光背景色对（保持白字高对比，不刺眼）。 */
    private val darkGlowPalettes = mapOf(
        "vice-city-police" to (Color(0xFF061636) to Color(0xFF0A244E)),
        "flash-fm" to (Color(0xFF331024) to Color(0xFF3A1F0D)),
        "emotion-98-3" to (Color(0xFF361214) to Color(0xFF2E180B)),
        "vice-city-fm" to (Color(0xFF281233) to Color(0xFF381028)),
        "v-rock" to (Color(0xFF300B0F) to Color(0xFF1A080C)),
        "wktt" to (Color(0xFF0D1B42) to Color(0xFF1B1028)),
        "kaleidoscope-fm" to (Color(0xFF24093B) to Color(0xFF120C2E)),
        "radio-la-ola" to (Color(0xFF261238) to Color(0xFF130E24)),
        "circoloco-records-radio" to (Color(0xFF360B0C) to Color(0xFF1C0809)),
        "cocoteo-fm" to (Color(0xFF301228) to Color(0xFF1C1B38)),
        "worldwide-fm" to (Color(0xFF381605) to Color(0xFF210E05)),
        "the-vault-radio" to (Color(0xFF340C17) to Color(0xFF2B0820)),
        "radio-on-u" to (Color(0xFF29200A) to Color(0xFF0B2413)),
        "stockyard-fm" to (Color(0xFF0B2633) to Color(0xFF121C24)),
        "vcrr" to (Color(0xFF0B1C22) to Color(0xFF142419)),
        "honey-fm" to (Color(0xFF261D12) to Color(0xFF1A140B)),
        "gloriana-blues-radio" to (Color(0xFF2B220B) to Color(0xFF1C1709))
    )

    private val bitmapCache = ConcurrentHashMap<String, ImageBitmap>()
    @Volatile private var agencyIndexLoaded = false
    @Volatile private var songMapLoaded = false
    private val enIndex = HashMap<String, ArrayList<AgencyEntry>>()
    private val zhEntries = ArrayList<ZhAgencyEntry>()
    private val songStationBySlug = HashMap<String, String>()

    private data class AgencyEntry(
        val tokens: List<String>,
        val priority: Int,
        val weight: Double,
        val agency: PoliceAgencyInfo,
        val needsLocative: Boolean
    )

    private data class ZhAgencyEntry(
        val term: String,
        val agency: PoliceAgencyInfo,
        val priority: Int
    )

    private val tokenMap = mapOf(
        "st" to "street", "saint" to "street",
        "ave" to "avenue", "av" to "avenue",
        "blvd" to "boulevard", "dr" to "drive", "rd" to "road",
        "ln" to "lane", "ct" to "court", "cir" to "circle", "pl" to "place",
        "pkwy" to "parkway", "hwy" to "highway", "ter" to "terrace",
        "trl" to "trail", "sq" to "square", "cswy" to "causeway", "expy" to "expressway",
        "n" to "north", "s" to "south", "e" to "east", "w" to "west",
        "ne" to "northeast", "nw" to "northwest",
        "se" to "southeast", "sw" to "southwest",
        "mt" to "mount", "ft" to "fort"
    )

    private val locativePreps = setOf(
        "at", "in", "on", "near", "to", "from", "around", "past", "outside",
        "inside", "behind", "beside", "off", "along", "onto", "toward",
        "towards", "via", "across", "beyond", "by", "under", "over",
        "between", "into", "within"
    )

    fun loadLogoBitmap(context: Context, assetName: String): ImageBitmap? {
        bitmapCache[assetName]?.let { return it }
        val fileName = if (assetName.endsWith(".png")) assetName else "$assetName.png"
        return runCatching {
            context.assets.open("logos/$fileName").use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()?.also { bmp ->
                    if (bitmapCache.size < 64) {
                        bitmapCache[assetName] = bmp
                    }
                }
            }
        }.getOrNull()
    }

    @Synchronized
    private fun ensureSongMap(context: Context) {
        if (songMapLoaded) return
        songMapLoaded = true
        runCatching {
            context.assets.open("logos/song_stations.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val idx = line.indexOf('|')
                    if (idx > 0 && idx + 1 < line.length) {
                        songStationBySlug[line.substring(0, idx)] = line.substring(idx + 1).trim()
                    }
                }
            }
        }
    }

    private fun toSongSlug(raw: String): String {
        val cleaned = raw
            .replace("♪", "")
            .replace("’", "")
            .replace("'", "")
            .replace("‘", "")
            .trim()
            .lowercase()
        val sb = StringBuilder(cleaned.length)
        var lastUnderscore = true
        for (ch in cleaned) {
            if (ch in 'a'..'z' || ch in '0'..'9') {
                sb.append(ch)
                lastUnderscore = false
            } else if (!lastUnderscore) {
                sb.append('_')
                lastUnderscore = true
            }
        }
        return sb.toString().trim('_')
    }

    fun lookupSongStation(context: Context, title: String, stationZh: String, stationEn: String): String? {
        ensureSongMap(context)
        val candidates = listOf(title, stationZh, stationEn)
        for (raw in candidates) {
            if (raw.isBlank()) continue
            val slug = toSongSlug(raw)
            if (slug.isNotEmpty()) {
                songStationBySlug[slug]?.let { return it }
            }
            // 去除括号后缀如 (Remix) / (feat. xxx) 再试一次
            val stripped = raw.replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), "").trim()
            if (stripped != raw && stripped.isNotEmpty()) {
                val slug2 = toSongSlug(stripped)
                if (slug2.isNotEmpty()) {
                    songStationBySlug[slug2]?.let { return it }
                }
            }
        }
        return null
    }

    fun resolveStationVisual(
        context: Context,
        packId: String,
        stationEn: String,
        stationZh: String,
        trackTitle: String,
        policeAgency: PoliceAgencyInfo?
    ): StationVisualInfo {
        if (packId == "police") {
            val agency = policeAgency ?: defaultPoliceAgency
            val (top, bottom) = darkGlowPalettes["vice-city-police"]!!
            return StationVisualInfo(
                logoAsset = agency.logoAsset,
                titleZh = agency.nameZh,
                titleEn = agency.nameEn,
                glowTop = top,
                glowBottom = bottom,
                isSquareArtwork = false
            )
        }
        if (packId == "npc") {
            return StationVisualInfo(
                logoAsset = null,
                titleZh = "路人对话",
                titleEn = "Vice City Locals",
                glowTop = Color(0xFF0A221B),
                glowBottom = Color(0xFF09141C),
                isSquareArtwork = false
            )
        }
        // 音乐库：优先用 787 首歌曲静态映射反查真实所属电台！
        val mappedSongStation = if (packId == "music") {
            lookupSongStation(context, trackTitle, stationZh, stationEn)
        } else null

        val probe = "${mappedSongStation.orEmpty()} $stationEn $stationZh $trackTitle".lowercase()
        val logo = logoKeywords.firstOrNull { probe.contains(it.first) }?.second
        val effectiveStationEn = mappedSongStation ?: stationEn
        val normEn = effectiveStationEn.trim().lowercase().replace("’", "'").replace("‘", "'")
        val officialZh = if (packId == "music") {
            val songTitle = trackTitle.ifBlank { stationZh }.ifBlank { "电台音乐" }
            if (songTitle.startsWith("♪")) songTitle else "♪ $songTitle"
        } else {
            stationZhNames[normEn] ?: stationZh.ifBlank { "电台节目" }
        }
        val displayEn = if (packId == "music") {
            val stationLabel = mappedSongStation?.let { stationZhNames[it.lowercase()] ?: it }
            val artist = stationEn.trim()
            when {
                stationLabel != null && artist.isNotEmpty() -> "$artist · $stationLabel"
                stationLabel != null -> stationLabel
                artist.isNotEmpty() -> artist
                else -> ""
            }
        } else {
            stationEn.ifBlank { trackTitle }
        }
        val (top, bottom) = logo?.let { darkGlowPalettes[it] } ?: when (packId) {
            "music" -> Color(0xFF291F09) to Color(0xFF1A110C)
            else -> Color(0xFF131629) to Color(0xFF0A0D18)
        }
        return StationVisualInfo(
            logoAsset = logo,
            titleZh = officialZh,
            titleEn = displayEn,
            glowTop = top,
            glowBottom = bottom,
            isSquareArtwork = logo != null && logo in squareArtworks
        )
    }

    fun localizedSpeaker(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val lower = text.lowercase()
        return when {
            "heli" in lower || "air unit" in lower || "chopper" in lower || "aviation" in lower -> "空中支援"
            "central" in lower || "dispatch" in lower || "control" in lower || "operator" in lower -> "调度中心"
            "supervisor" in lower || "chief" in lower || "captain" in lower -> "指挥主管"
            "swat" in lower || "noose" in lower -> "特警"
            "unit" in lower || "officer" in lower || "patrol" in lower || "deputy" in lower || "trooper" in lower -> "巡逻警员"
            text.any { it.code in 0x4E00..0x9FFF } -> text
            else -> text
        }
    }

    @Synchronized
    private fun ensureAgencyIndex(context: Context) {
        if (agencyIndexLoaded) return
        agencyIndexLoaded = true
        runCatching {
            context.assets.open("logos/police_agencies.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val parts = line.split('|', limit = 5)
                    if (parts.size != 5) return@forEach
                    val priority = parts[0].toIntOrNull() ?: return@forEach
                    val agency = agencyByLogo[parts[1]] ?: return@forEach
                    val weight = parts[2].toDoubleOrNull() ?: 1.0
                    val code = parts[3]
                    val phrase = parts[4].trim()
                    if (phrase.isEmpty()) return@forEach
                    if (code == "z") {
                        zhEntries.add(ZhAgencyEntry(phrase, agency, priority))
                    } else {
                        val toks = phrase.split(' ').filter { it.isNotEmpty() }
                        if (toks.isNotEmpty()) {
                            enIndex.getOrPut(toks[0]) { ArrayList() }.add(
                                AgencyEntry(
                                    tokens = toks,
                                    priority = priority,
                                    weight = weight,
                                    agency = agency,
                                    needsLocative = toks.size == 1 && priority > 0
                                )
                            )
                        }
                    }
                }
            }
            enIndex.values.forEach { list ->
                list.sortWith(compareByDescending<AgencyEntry> { it.tokens.size }
                    .thenBy { it.priority }
                    .thenByDescending { it.weight })
            }
            zhEntries.sortByDescending { it.term.length }
        }
    }

    /** 匹配警用台词归属的执法机构（英文优先，中文兜底；跨机构冲突保持粘性返回 null）。 */
    fun matchPoliceAgency(context: Context, textEn: String, textZh: String): PoliceAgencyInfo? {
        ensureAgencyIndex(context)
        val trimmedEn = textEn.trim().lowercase()
        if (trimmedEn.startsWith("all units") || trimmedEn.startsWith("all available units")) {
            return null
        }

        if (trimmedEn.isNotEmpty()) {
            val tokens = tokenizeEnglish(trimmedEn)
            var best: AgencyEntry? = null
            val matchedLogos = HashSet<String>()
            var hasExplicit = false
            for (i in tokens.indices) {
                val cands = enIndex[tokens[i]] ?: continue
                for (entry in cands) {
                    if (i + entry.tokens.size > tokens.size) continue
                    var ok = true
                    for (k in entry.tokens.indices) {
                        if (tokens[i + k] != entry.tokens[k]) {
                            ok = false
                            break
                        }
                    }
                    if (!ok) continue
                    if (entry.needsLocative) {
                        val start = maxOf(0, i - 3)
                        var hasPrep = false
                        for (p in start until i) {
                            if (tokens[p] in locativePreps) {
                                hasPrep = true
                                break
                            }
                        }
                        if (!hasPrep) continue
                    }
                    if (entry.priority == 0) hasExplicit = true
                    matchedLogos.add(entry.agency.logoAsset)
                    if (best == null || isBetter(entry, best)) {
                        best = entry
                    }
                    break
                }
            }
            if (best != null) {
                if (matchedLogos.size > 1 && !hasExplicit) return null
                return best.agency
            }
        }

        if (textZh.isNotBlank()) {
            for (z in zhEntries) {
                if (textZh.contains(z.term)) {
                    return z.agency
                }
            }
        }
        return null
    }

    private fun isBetter(a: AgencyEntry, b: AgencyEntry): Boolean {
        if (a.priority != b.priority) return a.priority < b.priority
        if (a.tokens.size != b.tokens.size) return a.tokens.size > b.tokens.size
        return a.weight > b.weight
    }

    private fun tokenizeEnglish(raw: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in raw) {
            if (ch in 'a'..'z' || ch in '0'..'9') {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                val tok = sb.toString()
                out.add(tokenMap[tok] ?: tok)
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) {
            val tok = sb.toString()
            out.add(tokenMap[tok] ?: tok)
        }
        return out
    }
}
