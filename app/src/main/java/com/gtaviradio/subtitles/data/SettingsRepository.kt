package com.gtaviradio.subtitles.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "subtitle_settings")

enum class LanguageMode(val label: String) {
    BILINGUAL("中英双语"),
    ZH_ONLY("仅中文"),
    EN_ONLY("仅原文")
}

enum class SensitivityLevel(val code: Int, val label: String) {
    STANDARD(0, "标准省电"),
    BALANCED(1, "增强均衡"),
    EXTREME(2, "极限高敏")
}

enum class MicPolicyOption(val code: Int, val label: String) {
    AUTO_ADAPTIVE(0, "自动全兼容多麦阵列"),
    TOP_OR_BACK_ONLY(1, "仅顶/背部麦"),
    BOTTOM_ONLY(2, "仅底部主麦"),
    SAFE_MONO(3, "安全兼容单麦")
}

enum class ScenePreset(val label: String, val desc: String) {
    BALANCED("均衡全能", "全频道开启 · 台标 + 警情 HUD"),
    NIGHT_MINIMAL("夜间极简", "纯黑护眼压暗 · 仅中英字幕"),
    POLICE_FOCUS("追捕专精", "放大警用滚屏 · 延长 HUD 停留"),
    MUSIC_IMMERSIVE("听歌沉浸", "聚焦电台与音乐 · 大封面大歌词")
}

data class SubtitleSettings(
    val languageMode: LanguageMode = LanguageMode.BILINGUAL,
    val fontSizeSp: Float = 28f,
    val enFontScale: Float = 0.72f,
    val lineHeightScale: Float = 1.24f,
    val showSpeakerTag: Boolean = true,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val strokeEnabled: Boolean = true,
    val bgOpacity: Float = 0.55f,
    val verticalPosition: Float = 0.85f,
    val horizontalMarginDp: Float = 48f,
    val syncOffsetMs: Int = 0,
    val silenceDb: Float = -70f,
    val micGain: Float = 1.0f,
    val showStatusPill: Boolean = true,
    val enableRadio: Boolean = true,
    val enableMusic: Boolean = true,
    val enableNpc: Boolean = true,
    val enablePolice: Boolean = false,
    val sensitivityLevel: SensitivityLevel = SensitivityLevel.BALANCED,
    val micPolicy: MicPolicyOption = MicPolicyOption.AUTO_ADAPTIVE,
    val policeMinHoldSec: Float = 10.0f,
    val enableTypeColors: Boolean = true,
    val showPoliceHudCard: Boolean = true,
    val hudPositionLeft: Boolean = true,
    val pureBlackMode: Boolean = false,
    val showIdleClock: Boolean = true,
    val burnInProtection: Boolean = false,
    val nightDimAlpha: Float = 0f,
    val enableBgService: Boolean = true,
    val enablePipMode: Boolean = true,
    val engineDualSession: Boolean = false,
    val useCustomTuning: Boolean = false,
    val customMinVotes: Int = 9,
    val customMargin: Float = 1.55f,
    val customStepMs: Int = 350,
    val inputAttenuationDb: Float = 0f,
    val autoLevelLimiter: Boolean = true,
    val hudCardRetentionSec: Float = 180f,
    val lanSubtitleAddress: String? = null,
    val lanWebServerEnabled: Boolean = false
) {
    fun applyPreset(preset: ScenePreset, policeInstalled: Boolean): SubtitleSettings = when (preset) {
        ScenePreset.BALANCED -> copy(
            pureBlackMode = false,
            showIdleClock = true,
            nightDimAlpha = 0f,
            fontSizeSp = 28f,
            enFontScale = 0.72f,
            showPoliceHudCard = true,
            policeMinHoldSec = 12f,
            hudCardRetentionSec = 180f,
            enableRadio = true,
            enableMusic = true,
            enableNpc = true,
            enablePolice = policeInstalled && enablePolice
        )
        ScenePreset.NIGHT_MINIMAL -> copy(
            pureBlackMode = true,
            showIdleClock = false,
            nightDimAlpha = 0.35f,
            burnInProtection = true,
            fontSizeSp = 26f,
            showPoliceHudCard = false,
            enableTypeColors = true
        )
        ScenePreset.POLICE_FOCUS -> copy(
            pureBlackMode = false,
            showIdleClock = true,
            nightDimAlpha = 0f,
            fontSizeSp = 30f,
            showPoliceHudCard = true,
            hudPositionLeft = true,
            policeMinHoldSec = 22f,
            hudCardRetentionSec = 240f,
            enableRadio = true,
            enableMusic = true,
            enableNpc = true,
            enablePolice = policeInstalled
        )
        ScenePreset.MUSIC_IMMERSIVE -> copy(
            pureBlackMode = false,
            showIdleClock = true,
            nightDimAlpha = 0f,
            fontSizeSp = 32f,
            enFontScale = 0.76f,
            showPoliceHudCard = false,
            enableRadio = true,
            enableMusic = true,
            enableNpc = false,
            enablePolice = false
        )
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val EN_FONT_SCALE = floatPreferencesKey("en_font_scale")
        val LINE_HEIGHT_SCALE = floatPreferencesKey("line_height_scale")
        val SHOW_SPEAKER_TAG = booleanPreferencesKey("show_speaker_tag")
        val TEXT_COLOR = longPreferencesKey("text_color")
        val STROKE_ENABLED = booleanPreferencesKey("stroke_enabled")
        val BG_OPACITY = floatPreferencesKey("bg_opacity")
        val VERTICAL_POS = floatPreferencesKey("vertical_pos")
        val HORIZONTAL_MARGIN = floatPreferencesKey("horizontal_margin")
        val SYNC_OFFSET_MS = intPreferencesKey("sync_offset_ms")
        val SILENCE_DB = floatPreferencesKey("silence_db")
        val MIC_GAIN = floatPreferencesKey("mic_gain")
        val SHOW_STATUS_PILL = booleanPreferencesKey("show_status_pill")
        val ENABLE_RADIO = booleanPreferencesKey("enable_radio")
        val ENABLE_MUSIC = booleanPreferencesKey("enable_music")
        val ENABLE_NPC = booleanPreferencesKey("enable_npc")
        val ENABLE_POLICE = booleanPreferencesKey("enable_police")
        val SENSITIVITY_LEVEL = stringPreferencesKey("sensitivity_level")
        val MIC_POLICY = stringPreferencesKey("mic_policy")
        val POLICE_MIN_HOLD_SEC = floatPreferencesKey("police_min_hold_sec")
        val ENABLE_TYPE_COLORS = booleanPreferencesKey("enable_type_colors")
        val SHOW_POLICE_HUD_CARD = booleanPreferencesKey("show_police_hud_card")
        val HUD_POSITION_LEFT = booleanPreferencesKey("hud_position_left")
        val PURE_BLACK_MODE = booleanPreferencesKey("pure_black_mode")
        val SHOW_IDLE_CLOCK = booleanPreferencesKey("show_idle_clock")
        val BURN_IN_PROTECTION = booleanPreferencesKey("burn_in_protection")
        val NIGHT_DIM_ALPHA = floatPreferencesKey("night_dim_alpha")
        val ENABLE_BG_SERVICE = booleanPreferencesKey("enable_bg_service")
        val ENABLE_PIP_MODE = booleanPreferencesKey("enable_pip_mode")
        val ENGINE_DUAL_SESSION = booleanPreferencesKey("engine_dual_session")
        val USE_CUSTOM_TUNING = booleanPreferencesKey("use_custom_tuning")
        val CUSTOM_MIN_VOTES = intPreferencesKey("custom_min_votes")
        val CUSTOM_MARGIN = floatPreferencesKey("custom_margin")
        val CUSTOM_STEP_MS = intPreferencesKey("custom_step_ms")
        val INPUT_ATTENUATION_DB = floatPreferencesKey("input_attenuation_db")
        val AUTO_LEVEL_LIMITER = booleanPreferencesKey("auto_level_limiter")
        val HUD_CARD_RETENTION_SEC = floatPreferencesKey("hud_card_retention_sec")
        val LAN_SUBTITLE_ADDRESS = stringPreferencesKey("lan_subtitle_address")
        val LAN_WEB_SERVER_ENABLED = booleanPreferencesKey("lan_web_server_enabled")
    }

    private fun readFromPreferences(p: androidx.datastore.preferences.core.Preferences): SubtitleSettings {
        val mode = runCatching {
            LanguageMode.valueOf(p[Keys.LANGUAGE_MODE] ?: LanguageMode.BILINGUAL.name)
        }.getOrDefault(LanguageMode.BILINGUAL)
        val sens = runCatching {
            SensitivityLevel.valueOf(p[Keys.SENSITIVITY_LEVEL] ?: SensitivityLevel.BALANCED.name)
        }.getOrDefault(SensitivityLevel.BALANCED)
        val micPol = runCatching {
            MicPolicyOption.valueOf(p[Keys.MIC_POLICY] ?: MicPolicyOption.AUTO_ADAPTIVE.name)
        }.getOrDefault(MicPolicyOption.AUTO_ADAPTIVE)
        return SubtitleSettings(
            languageMode = mode,
            fontSizeSp = p[Keys.FONT_SIZE_SP] ?: 28f,
            enFontScale = (p[Keys.EN_FONT_SCALE] ?: 0.72f).coerceIn(0.55f, 1.0f),
            lineHeightScale = (p[Keys.LINE_HEIGHT_SCALE] ?: 1.24f).coerceIn(1.08f, 1.55f),
            showSpeakerTag = p[Keys.SHOW_SPEAKER_TAG] ?: true,
            textColorArgb = p[Keys.TEXT_COLOR] ?: 0xFFFFFFFFL,
            strokeEnabled = p[Keys.STROKE_ENABLED] ?: true,
            bgOpacity = p[Keys.BG_OPACITY] ?: 0.55f,
            verticalPosition = p[Keys.VERTICAL_POS] ?: 0.85f,
            horizontalMarginDp = p[Keys.HORIZONTAL_MARGIN] ?: 48f,
            syncOffsetMs = p[Keys.SYNC_OFFSET_MS] ?: 0,
            silenceDb = p[Keys.SILENCE_DB] ?: -70f,
            micGain = p[Keys.MIC_GAIN] ?: 1.0f,
            showStatusPill = p[Keys.SHOW_STATUS_PILL] ?: true,
            enableRadio = p[Keys.ENABLE_RADIO] ?: true,
            enableMusic = p[Keys.ENABLE_MUSIC] ?: true,
            enableNpc = p[Keys.ENABLE_NPC] ?: true,
            enablePolice = p[Keys.ENABLE_POLICE] ?: false,
            sensitivityLevel = sens,
            micPolicy = micPol,
            policeMinHoldSec = p[Keys.POLICE_MIN_HOLD_SEC] ?: 10.0f,
            enableTypeColors = p[Keys.ENABLE_TYPE_COLORS] ?: true,
            showPoliceHudCard = p[Keys.SHOW_POLICE_HUD_CARD] ?: true,
            hudPositionLeft = p[Keys.HUD_POSITION_LEFT] ?: true,
            pureBlackMode = p[Keys.PURE_BLACK_MODE] ?: false,
            showIdleClock = p[Keys.SHOW_IDLE_CLOCK] ?: true,
            burnInProtection = p[Keys.BURN_IN_PROTECTION] ?: false,
            nightDimAlpha = (p[Keys.NIGHT_DIM_ALPHA] ?: 0f).coerceIn(0f, 0.72f),
            enableBgService = p[Keys.ENABLE_BG_SERVICE] ?: true,
            enablePipMode = p[Keys.ENABLE_PIP_MODE] ?: true,
            engineDualSession = p[Keys.ENGINE_DUAL_SESSION] ?: false,
            useCustomTuning = p[Keys.USE_CUSTOM_TUNING] ?: false,
            customMinVotes = p[Keys.CUSTOM_MIN_VOTES] ?: 9,
            customMargin = p[Keys.CUSTOM_MARGIN] ?: 1.55f,
            customStepMs = p[Keys.CUSTOM_STEP_MS] ?: 350,
            inputAttenuationDb = p[Keys.INPUT_ATTENUATION_DB] ?: 0f,
            autoLevelLimiter = p[Keys.AUTO_LEVEL_LIMITER] ?: true,
            hudCardRetentionSec = p[Keys.HUD_CARD_RETENTION_SEC] ?: 180f,
            lanSubtitleAddress = p[Keys.LAN_SUBTITLE_ADDRESS],
            lanWebServerEnabled = p[Keys.LAN_WEB_SERVER_ENABLED] ?: false
        )
    }

    val settingsFlow: Flow<SubtitleSettings> = context.dataStore.data.map { p ->
        readFromPreferences(p)
    }

    suspend fun update(transform: (SubtitleSettings) -> SubtitleSettings) {
        context.dataStore.edit { p ->
            val updated = transform(readFromPreferences(p))
            p[Keys.LANGUAGE_MODE] = updated.languageMode.name
            p[Keys.FONT_SIZE_SP] = updated.fontSizeSp
            p[Keys.EN_FONT_SCALE] = updated.enFontScale.coerceIn(0.55f, 1.0f)
            p[Keys.LINE_HEIGHT_SCALE] = updated.lineHeightScale.coerceIn(1.08f, 1.55f)
            p[Keys.SHOW_SPEAKER_TAG] = updated.showSpeakerTag
            p[Keys.TEXT_COLOR] = updated.textColorArgb
            p[Keys.STROKE_ENABLED] = updated.strokeEnabled
            p[Keys.BG_OPACITY] = updated.bgOpacity
            p[Keys.VERTICAL_POS] = updated.verticalPosition
            p[Keys.HORIZONTAL_MARGIN] = updated.horizontalMarginDp
            p[Keys.SYNC_OFFSET_MS] = updated.syncOffsetMs
            p[Keys.SILENCE_DB] = updated.silenceDb
            p[Keys.MIC_GAIN] = updated.micGain
            p[Keys.SHOW_STATUS_PILL] = updated.showStatusPill
            p[Keys.ENABLE_RADIO] = updated.enableRadio
            p[Keys.ENABLE_MUSIC] = updated.enableMusic
            p[Keys.ENABLE_NPC] = updated.enableNpc
            p[Keys.ENABLE_POLICE] = updated.enablePolice
            p[Keys.SENSITIVITY_LEVEL] = updated.sensitivityLevel.name
            p[Keys.MIC_POLICY] = updated.micPolicy.name
            p[Keys.POLICE_MIN_HOLD_SEC] = updated.policeMinHoldSec
            p[Keys.ENABLE_TYPE_COLORS] = updated.enableTypeColors
            p[Keys.SHOW_POLICE_HUD_CARD] = updated.showPoliceHudCard
            p[Keys.HUD_POSITION_LEFT] = updated.hudPositionLeft
            p[Keys.PURE_BLACK_MODE] = updated.pureBlackMode
            p[Keys.SHOW_IDLE_CLOCK] = updated.showIdleClock
            p[Keys.BURN_IN_PROTECTION] = updated.burnInProtection
            p[Keys.NIGHT_DIM_ALPHA] = updated.nightDimAlpha.coerceIn(0f, 0.72f)
            p[Keys.ENABLE_BG_SERVICE] = updated.enableBgService
            p[Keys.ENABLE_PIP_MODE] = updated.enablePipMode
            p[Keys.ENGINE_DUAL_SESSION] = updated.engineDualSession
            p[Keys.USE_CUSTOM_TUNING] = updated.useCustomTuning
            p[Keys.CUSTOM_MIN_VOTES] = updated.customMinVotes
            p[Keys.CUSTOM_MARGIN] = updated.customMargin
            p[Keys.CUSTOM_STEP_MS] = updated.customStepMs
            p[Keys.INPUT_ATTENUATION_DB] = updated.inputAttenuationDb
            p[Keys.AUTO_LEVEL_LIMITER] = updated.autoLevelLimiter
            p[Keys.HUD_CARD_RETENTION_SEC] = updated.hudCardRetentionSec
            if (updated.lanSubtitleAddress.isNullOrBlank()) {
                p.remove(Keys.LAN_SUBTITLE_ADDRESS)
            } else {
                p[Keys.LAN_SUBTITLE_ADDRESS] = updated.lanSubtitleAddress.trim()
            }
            p[Keys.LAN_WEB_SERVER_ENABLED] = updated.lanWebServerEnabled
        }
    }
}
