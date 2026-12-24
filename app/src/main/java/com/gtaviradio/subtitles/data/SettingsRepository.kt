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

data class SubtitleSettings(
    val languageMode: LanguageMode = LanguageMode.BILINGUAL,
    val fontSizeSp: Float = 28f,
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
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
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

    val settingsFlow: Flow<SubtitleSettings> = context.dataStore.data.map { p ->
        val modeName = p[Keys.LANGUAGE_MODE] ?: LanguageMode.BILINGUAL.name
        val mode = runCatching { LanguageMode.valueOf(modeName) }.getOrDefault(LanguageMode.BILINGUAL)
        val sens = runCatching {
            SensitivityLevel.valueOf(p[Keys.SENSITIVITY_LEVEL] ?: SensitivityLevel.BALANCED.name)
        }.getOrDefault(SensitivityLevel.BALANCED)
        val micPol = runCatching {
            MicPolicyOption.valueOf(p[Keys.MIC_POLICY] ?: MicPolicyOption.AUTO_ADAPTIVE.name)
        }.getOrDefault(MicPolicyOption.AUTO_ADAPTIVE)
        SubtitleSettings(
            languageMode = mode,
            fontSizeSp = p[Keys.FONT_SIZE_SP] ?: 28f,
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

    suspend fun update(transform: (SubtitleSettings) -> SubtitleSettings) {
        context.dataStore.edit { p ->
            val current = SubtitleSettings(
                languageMode = runCatching {
                    LanguageMode.valueOf(p[Keys.LANGUAGE_MODE] ?: LanguageMode.BILINGUAL.name)
                }.getOrDefault(LanguageMode.BILINGUAL),
                fontSizeSp = p[Keys.FONT_SIZE_SP] ?: 28f,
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
                sensitivityLevel = runCatching {
                    SensitivityLevel.valueOf(p[Keys.SENSITIVITY_LEVEL] ?: SensitivityLevel.BALANCED.name)
                }.getOrDefault(SensitivityLevel.BALANCED),
                micPolicy = runCatching {
                    MicPolicyOption.valueOf(p[Keys.MIC_POLICY] ?: MicPolicyOption.AUTO_ADAPTIVE.name)
                }.getOrDefault(MicPolicyOption.AUTO_ADAPTIVE),
                policeMinHoldSec = p[Keys.POLICE_MIN_HOLD_SEC] ?: 10.0f,
                enableTypeColors = p[Keys.ENABLE_TYPE_COLORS] ?: true,
                showPoliceHudCard = p[Keys.SHOW_POLICE_HUD_CARD] ?: true,
                hudPositionLeft = p[Keys.HUD_POSITION_LEFT] ?: true,
                pureBlackMode = p[Keys.PURE_BLACK_MODE] ?: false,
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
            val next = transform(current)
            p[Keys.LANGUAGE_MODE] = next.languageMode.name
            p[Keys.FONT_SIZE_SP] = next.fontSizeSp
            p[Keys.TEXT_COLOR] = next.textColorArgb
            p[Keys.STROKE_ENABLED] = next.strokeEnabled
            p[Keys.BG_OPACITY] = next.bgOpacity
            p[Keys.VERTICAL_POS] = next.verticalPosition
            p[Keys.HORIZONTAL_MARGIN] = next.horizontalMarginDp
            p[Keys.SYNC_OFFSET_MS] = next.syncOffsetMs
            p[Keys.SILENCE_DB] = next.silenceDb
            p[Keys.MIC_GAIN] = next.micGain
            p[Keys.SHOW_STATUS_PILL] = next.showStatusPill
            p[Keys.ENABLE_RADIO] = next.enableRadio
            p[Keys.ENABLE_MUSIC] = next.enableMusic
            p[Keys.ENABLE_NPC] = next.enableNpc
            p[Keys.ENABLE_POLICE] = next.enablePolice
            p[Keys.SENSITIVITY_LEVEL] = next.sensitivityLevel.name
            p[Keys.MIC_POLICY] = next.micPolicy.name
            p[Keys.POLICE_MIN_HOLD_SEC] = next.policeMinHoldSec
            p[Keys.ENABLE_TYPE_COLORS] = next.enableTypeColors
            p[Keys.SHOW_POLICE_HUD_CARD] = next.showPoliceHudCard
            p[Keys.HUD_POSITION_LEFT] = next.hudPositionLeft
            p[Keys.PURE_BLACK_MODE] = next.pureBlackMode
            p[Keys.ENGINE_DUAL_SESSION] = next.engineDualSession
            p[Keys.USE_CUSTOM_TUNING] = next.useCustomTuning
            p[Keys.CUSTOM_MIN_VOTES] = next.customMinVotes
            p[Keys.CUSTOM_MARGIN] = next.customMargin
            p[Keys.CUSTOM_STEP_MS] = next.customStepMs
            p[Keys.INPUT_ATTENUATION_DB] = next.inputAttenuationDb
            p[Keys.AUTO_LEVEL_LIMITER] = next.autoLevelLimiter
            p[Keys.HUD_CARD_RETENTION_SEC] = next.hudCardRetentionSec
            val lanAddress = next.lanSubtitleAddress
            if (lanAddress == null) p.remove(Keys.LAN_SUBTITLE_ADDRESS)
            else p[Keys.LAN_SUBTITLE_ADDRESS] = lanAddress
            p[Keys.LAN_WEB_SERVER_ENABLED] = next.lanWebServerEnabled
        }
    }
}
