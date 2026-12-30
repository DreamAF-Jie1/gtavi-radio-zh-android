package com.gtaviradio.subtitles.data

import org.json.JSONObject

/** 单件衣物记录（按部位覆盖，支持 removedItem 移除）。 */
data class HudClothingItem(
    val part: String,
    val text: String,
    val subjectId: String = "unattributed"
)

/** 单个支援单位记录（带独立时间戳，到期单独消失）。 */
data class HudUnitItem(
    val unit: String,
    val stage: String,
    val updatedAtMs: Long = 0L
)

/** 警情状态卡快照（供 Jetpack Compose 直接渲染，支持分项独立消失）。 */
data class PoliceHudSnapshot(
    val visualState: String = "",
    val visualLabel: String = "",
    val searchState: String = "",
    val searchLabel: String = "",
    val suspectsLabel: String = "",
    val names: List<String> = emptyList(),
    val appearanceParts: List<String> = emptyList(),
    val clothing: List<HudClothingItem> = emptyList(),
    val unattributedClothing: List<String> = emptyList(),
    val vehicle: String = "",
    val location: String = "",
    val destination: String = "",
    val units: List<HudUnitItem> = emptyList(),
    val threatLabel: String = "",
    val bannerAlert: String = "",
    val isAlert: Boolean = false,
    val updatedAtElapsedMs: Long = 0L,
    val cardExpireAtMs: Long = 0L,
    val cardDurationMs: Long = 180_000L,
    val bannerExpireAtMs: Long = 0L,
    val bannerDurationMs: Long = 30_000L,
    val alertPulseToken: Long = 0L
) {
    val hasContent: Boolean
        get() = visualLabel.isNotEmpty() || searchLabel.isNotEmpty() || suspectsLabel.isNotEmpty() ||
            names.isNotEmpty() || appearanceParts.isNotEmpty() || clothing.isNotEmpty() ||
            vehicle.isNotEmpty() || location.isNotEmpty() || destination.isNotEmpty() ||
            units.isNotEmpty() || threatLabel.isNotEmpty() || bannerAlert.isNotEmpty()

    /** 卡片顶部主标题，对齐 Veyra 采集卡原版语义（如「末次：报告目视」「目视追捕」）。 */
    val headline: String
        get() = when {
            visualState == "reported" -> "末次：报告目视"
            visualState == "suspected" -> "末次：疑似发现"
            visualLabel.isNotEmpty() && searchState == "active" && visualState == "lost" ->
                "$visualLabel · $searchLabel"
            visualLabel.isNotEmpty() -> visualLabel
            searchLabel.isNotEmpty() -> searchLabel
            bannerAlert.isNotEmpty() -> bannerAlert
            threatLabel.isNotEmpty() -> threatLabel
            else -> "警情通报"
        }

    /** 左栏（嫌犯）标题。 */
    val suspectTitle: String
        get() = when {
            names.isNotEmpty() -> names.joinToString(" / ")
            suspectsLabel.isNotEmpty() -> "嫌犯 $suspectsLabel"
            else -> "嫌犯"
        }

    /** 左栏（嫌犯）描述文字（以「·」分隔，如「男性 · 健壮 · 30岁」）。 */
    val suspectBody: String
        get() = appearanceParts.joinToString(" · ")

    /** 右栏（未归属）衣物文字列表。 */
    val rightColumnClothing: List<String>
        get() = if (unattributedClothing.isNotEmpty()) unattributedClothing else clothing.map { it.text }
}

/**
 * 警情状态归约器（支持分项独立生命周期消失，对齐 Veyra 采集卡原版）：
 *  - 底部红底警报横幅（路障已设置 / 重大事件）：独立 30 秒过期，到期仅收起红条；
 *  - 支援单位（空中单位 / 战术单位等）：每条独立 45 秒过期，逐条消失；
 *  - 武器威胁框（可能携带武器）：独立保存，不被路障/重大事件覆盖；
 *  - 整张警情画像卡：默认保留 180 秒（可调 60~300 秒）；收到撤回指令 standdown 后缩短为 18 秒自然退场。
 */
class PoliceHudReducer(
    @Volatile var expireMs: Long = 180_000L,
    private val bannerExpireMs: Long = 30_000L,
    private val unitExpireMs: Long = 45_000L,
    private val standdownExpireMs: Long = 18_000L
) {
    private var visualState: String = ""
    private var visualLabel: String = ""
    private var searchState: String = ""
    private var searchLabel: String = ""
    private var suspectsLabel: String = ""
    private val names = ArrayList<String>()
    private val appearanceMap = LinkedHashMap<String, String>()
    private val clothingList = ArrayList<HudClothingItem>()
    private var vehicle: String = ""
    private var location: String = ""
    private var destination: String = ""
    private val units = ArrayList<HudUnitItem>()
    private var threatLabel: String = ""
    private var bannerAlert: String = ""
    private var bannerUpdatedAtMs: Long = 0L
    private var standdownAtMs: Long = 0L
    private var updatedAtMs: Long = 0L
    private var alertPulseToken: Long = 0L

    fun apply(items: List<PoliceEffectItem>, nowElapsedMs: Long): PoliceHudSnapshot? {
        if (items.isEmpty()) return currentSnapshot(nowElapsedMs)
        var touched = false
        for (item in items) {
            val v = item.values
            when (item.target) {
                "visual" -> {
                    val state = str(v, "state")
                    val label = visualLabelOf(state) ?: chinese(str(v, "detail"))
                    if (label.isNotEmpty()) {
                        visualState = state
                        visualLabel = label
                        if (state != "lost") standdownAtMs = 0L
                        touched = true
                    }
                }
                "suspects" -> {
                    val label = chinese(str(v, "label")).ifEmpty { suspectLabelOf(str(v, "state")) }
                    if (label.isNotEmpty()) {
                        suspectsLabel = label
                        touched = true
                    }
                }
                "clothing" -> {
                    if (mergeClothing(v)) touched = true
                }
                "appearance" -> {
                    if (mergeAppearance(v)) touched = true
                }
                "mobility" -> {
                    val text = vehicleTextOf(v)
                    if (text.isNotEmpty()) {
                        vehicle = text
                        touched = true
                    }
                }
                "location" -> {
                    if (mergeLocation(v, nowElapsedMs)) touched = true
                }
                "deployment" -> {
                    if (mergeDeployment(v, nowElapsedMs)) touched = true
                }
                "search" -> {
                    val state = str(v, "state")
                    val label = searchLabelOf(state)
                    if (label.isNotEmpty()) {
                        searchState = state
                        searchLabel = label
                        if (state == "standdown") {
                            standdownAtMs = nowElapsedMs
                        } else {
                            standdownAtMs = 0L
                        }
                        touched = true
                    }
                }
                "majorEvent" -> {
                    val label = chinese(str(v, "label"))
                    if (label.isNotEmpty()) {
                        bannerAlert = label
                        bannerUpdatedAtMs = nowElapsedMs
                        alertPulseToken++
                        touched = true
                    }
                }
                "threat" -> {
                    val label = chinese(str(v, "label")).ifEmpty { chinese(str(v, "weaponClass")) }
                    if (label.isNotEmpty()) {
                        threatLabel = if (label.contains("武器") || label.contains("持")) label else "可能携带$label"
                        alertPulseToken++
                        touched = true
                    }
                }
            }
        }
        if (touched) {
            updatedAtMs = nowElapsedMs
        }
        return currentSnapshot(nowElapsedMs)
    }

    fun currentSnapshot(nowElapsedMs: Long): PoliceHudSnapshot? {
        if (updatedAtMs <= 0L) return null
        // 收到撤回指令后快速收起，否则按整卡保留时长
        if (standdownAtMs > 0L && nowElapsedMs - standdownAtMs > standdownExpireMs) {
            clear()
            return null
        }
        if (nowElapsedMs - updatedAtMs > expireMs) {
            clear()
            return null
        }

        // 分项独立过期清理：红底横幅（30s）与支援单位（45s）各自到期单独消失
        if (bannerAlert.isNotEmpty() && bannerUpdatedAtMs > 0L && nowElapsedMs - bannerUpdatedAtMs > bannerExpireMs) {
            bannerAlert = ""
            bannerUpdatedAtMs = 0L
        }
        units.removeAll { it.updatedAtMs > 0L && nowElapsedMs - it.updatedAtMs > unitExpireMs }

        val unattributed = clothingList.filter { it.subjectId == "unattributed" }.map { it.text }
        val activeDuration = if (standdownAtMs > 0L) standdownExpireMs else expireMs
        val activeExpireAt = if (standdownAtMs > 0L) standdownAtMs + standdownExpireMs else updatedAtMs + expireMs
        val bExpireAt = if (bannerAlert.isNotEmpty() && bannerUpdatedAtMs > 0L) bannerUpdatedAtMs + bannerExpireMs else 0L
        val snap = PoliceHudSnapshot(
            visualState = visualState,
            visualLabel = visualLabel,
            searchState = searchState,
            searchLabel = searchLabel,
            suspectsLabel = suspectsLabel,
            names = names.toList(),
            appearanceParts = appearanceMap.values.toList(),
            clothing = clothingList.toList(),
            unattributedClothing = unattributed,
            vehicle = vehicle,
            location = location,
            destination = destination,
            units = units.toList(),
            threatLabel = threatLabel,
            bannerAlert = bannerAlert,
            isAlert = threatLabel.isNotEmpty() || bannerAlert.isNotEmpty(),
            updatedAtElapsedMs = updatedAtMs,
            cardExpireAtMs = activeExpireAt,
            cardDurationMs = activeDuration,
            bannerExpireAtMs = bExpireAt,
            bannerDurationMs = bannerExpireMs,
            alertPulseToken = alertPulseToken
        )
        return if (snap.hasContent) snap else null
    }

    fun clear() {
        visualState = ""
        visualLabel = ""
        searchState = ""
        searchLabel = ""
        suspectsLabel = ""
        names.clear()
        appearanceMap.clear()
        clothingList.clear()
        vehicle = ""
        location = ""
        destination = ""
        units.clear()
        threatLabel = ""
        bannerAlert = ""
        bannerUpdatedAtMs = 0L
        standdownAtMs = 0L
        updatedAtMs = 0L
    }

    private fun mergeClothing(v: JSONObject): Boolean {
        var changed = false
        val subjectId = str(v, "subjectId").ifEmpty { "unattributed" }
        val parts = v.optJSONObject("parts")
        if (parts != null) {
            val keys = parts.keys()
            while (keys.hasNext()) {
                val part = keys.next()
                val detail = parts.optJSONObject(part) ?: continue
                val text = clothingTextOf(detail)
                if (text.isNotEmpty()) {
                    clothingList.removeAll { it.part == part }
                    clothingList.add(HudClothingItem(part, text, subjectId))
                    changed = true
                }
            }
            while (clothingList.size > 4) {
                clothingList.removeAt(0)
            }
        }
        val removed = chinese(str(v, "removedItem"))
        if (removed.isNotEmpty()) {
            val removedAny = clothingList.removeAll { it.text.contains(removed) || removed.contains(it.text) }
            if (removedAny) changed = true
        }
        return changed
    }

    private fun mergeAppearance(v: JSONObject): Boolean {
        var changed = false
        val attrs = v.optJSONObject("attributes")
        if (attrs != null) {
            val keys = attrs.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val detail = attrs.optJSONObject(key) ?: continue
                val desc = chinese(str(detail, "description"))
                if (desc.isNotEmpty()) {
                    val label = attributeLabelOf(key)
                    val valueText = if (label.isNotEmpty() && !desc.startsWith(label)) "$label $desc" else desc
                    appearanceMap[key] = valueText
                    changed = true
                }
            }
            while (appearanceMap.size > 4) {
                val firstKey = appearanceMap.keys.firstOrNull() ?: break
                appearanceMap.remove(firstKey)
            }
        }
        val name = chinese(str(v, "name"))
        if (name.isNotEmpty() && !names.contains(name)) {
            names.add(name)
            while (names.size > 2) names.removeAt(0)
            changed = true
        }
        return changed
    }

    private fun mergeLocation(v: JSONObject, nowMs: Long): Boolean {
        val place = chinese(str(v, "place"))
        if (place.isEmpty()) return false
        val direction = chinese(str(v, "direction"))
        val text = if (direction.isNotEmpty()) "$place · $direction" else place
        val role = str(v, "role").ifEmpty { "reported" }
        if (role == "roadblock_site") {
            destination = text
            bannerAlert = "路障已设置 · $place"
            bannerUpdatedAtMs = nowMs
            alertPulseToken++
        } else if (role == "police_destination") {
            destination = text
        } else {
            location = text
        }
        return true
    }

    private fun mergeDeployment(v: JSONObject, nowMs: Long): Boolean {
        val unit = str(v, "unit")
        if (unit.isEmpty()) return false
        val stage = stageLabelOf(str(v, "stage"))
        // 路障部署/就位时同时触发采集卡同款底部独立红底横幅（30s 自动消失）
        if (unit.contains("路障") || unit.contains("roadblock", ignoreCase = true) ||
            unit.contains("钉刺") || unit.contains("spike", ignoreCase = true)
        ) {
            bannerAlert = if (stage.isNotEmpty()) "$unit$stage" else "${unit}已设置"
            bannerUpdatedAtMs = nowMs
            alertPulseToken++
        } else if (unit.contains("空") || unit.contains("直升") || unit.contains("战术") || unit.contains("特警")) {
            alertPulseToken++
        }
        val existingIdx = units.indexOfFirst { it.unit == unit }
        if (existingIdx >= 0) {
            val prev = units.removeAt(existingIdx)
            units.add(0, HudUnitItem(unit, stage.ifEmpty { prev.stage }, nowMs))
        } else {
            units.add(0, HudUnitItem(unit, stage, nowMs))
        }
        while (units.size > 3) {
            units.removeAt(units.lastIndex)
        }
        return true
    }

    companion object {
        private fun str(obj: JSONObject, key: String): String {
            if (!obj.has(key) || obj.isNull(key)) return ""
            return obj.optString(key, "").trim()
        }

        private fun chinese(text: String): String {
            if (text.isEmpty()) return ""
            return if (text.any { it.code in 0x4E00..0x9FFF }) text else ""
        }

        private fun clothingTextOf(detail: JSONObject): String {
            val type = chinese(str(detail, "type"))
            val color = chinese(str(detail, "colorLabel"))
            return when {
                color.isNotEmpty() && type.isNotEmpty() -> "$color$type"
                type.isNotEmpty() -> type
                color.isNotEmpty() -> color
                else -> ""
            }
        }

        private fun vehicleTextOf(v: JSONObject): String {
            val color = chinese(str(v, "colorLabel"))
            val model = chinese(str(v, "model")).ifEmpty { chinese(str(v, "vehicleClass")) }
            val dir = chinese(str(v, "direction"))
            var text = "$color$model"
            if (text.isEmpty()) {
                text = when (str(v, "mode")) {
                    "motorcycle" -> "摩托车"
                    "boat" -> "船只"
                    "aircraft" -> "飞机"
                    "parachute" -> "跳伞"
                    "car", "vehicle" -> "车辆"
                    else -> ""
                }
            }
            if (text.isEmpty()) return ""
            return if (dir.isNotEmpty()) "$text · $dir" else text
        }

        private fun attributeLabelOf(key: String): String = when (key) {
            "gender" -> ""
            "height" -> "身高"
            "build" -> ""
            "age" -> ""
            "hair" -> "发型"
            "eyewear" -> "眼镜"
            "face_covering" -> "面罩"
            "affiliation" -> "所属"
            else -> ""
        }

        private fun visualLabelOf(state: String): String? = when (state) {
            "visual" -> "目视追捕"
            "regained" -> "重新目视"
            "lost", "visual_lost" -> "失去目视"
            "reported" -> "报告目视"
            "suspected" -> "疑似发现"
            else -> null
        }

        private fun searchLabelOf(state: String): String = when (state) {
            "active" -> "搜寻中"
            "ordered" -> "已下达搜索指令"
            "standdown" -> "已下达撤回指令"
            else -> ""
        }

        private fun suspectLabelOf(state: String): String = when (state) {
            "single" -> "1名"
            "multiple" -> "多名"
            else -> ""
        }

        private fun stageLabelOf(stage: String): String = when (stage) {
            "ordered" -> "已下令"
            "dispatched" -> "已派遣"
            "en_route" -> "在路上"
            "requested" -> "已请求"
            "deploying" -> "部署中"
            "on_scene" -> "已到场"
            else -> ""
        }
    }
}
