package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

// 外观偏好不进入计算请求，只影响主题浅深显示。
enum class AppearanceMode { SYSTEM, LIGHT, DARK }

// 保留历史枚举名仅供读取旧版 settings.json 校验兼容。
enum class VisualStyle { SONG_PORCELAIN, MIST_FROST }

data class AppSettings(
    val ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
    val fortuneStartMethod: FortuneStartMethod = FortuneStartMethod.TRADITIONAL_SECONDS,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
) {
    // 阶段 2b 定案：砍掉冗余的 4 种起运算法选择，固定采用传统按秒折算；读取旧文件仍兼容不报错。
    fun toCalculationSettings(): CalculationSettings = CalculationSettings(
        ziHourRule = ziHourRule,
        fortuneStartMethod = FortuneStartMethod.TRADITIONAL_SECONDS,
    )
}

// schemaVersion 不设默认值，防止缺字段的损坏 JSON 被静默当成第 1 版解析。
// 枚举一律存稳定名称字符串，不存序号，也不直接序列化核心领域对象或界面状态。
// visualStyle / reduceTransparency / gentleMotion 为历史兼容字段：读取旧版 settings.json（含 MIST_FROST）平滑回退宋瓷，不报错拒读。
@Serializable
data class SettingsDto(
    val schemaVersion: Int,
    val ziHourRule: String,
    val fortuneStartMethod: String,
    val appearanceMode: String,
    val visualStyle: String = VisualStyle.SONG_PORCELAIN.name,
    val reduceTransparency: Boolean = false,
    val gentleMotion: Boolean = false,
)

sealed interface SettingsLoadState {
    data object Loading : SettingsLoadState
    data class Ready(val settings: AppSettings) : SettingsLoadState
    data class Failed(val reason: String) : SettingsLoadState
}

sealed interface SaveOutcome {
    data class Success(val settings: AppSettings) : SaveOutcome
    data class Failure(val reason: String) : SaveOutcome
}

internal class SettingsFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal object SettingsCodec {
    const val CURRENT_SCHEMA_VERSION: Int = 1

    // 严格模式：拒绝未知字段并强制写出默认值字段，便于版本校验。
    private val json: Json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
    }

    fun encode(settings: AppSettings): ByteArray {
        val dto = SettingsDto(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            ziHourRule = settings.ziHourRule.name,
            fortuneStartMethod = settings.fortuneStartMethod.name,
            appearanceMode = settings.appearanceMode.name,
            visualStyle = VisualStyle.SONG_PORCELAIN.name,
            reduceTransparency = false,
            gentleMotion = false,
        )
        return json.encodeToString(dto).toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): AppSettings {
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            throw SettingsFormatException("设置文件不是有效的 UTF-8 文本", e)
        }

        val dto = try {
            json.decodeFromString<SettingsDto>(text)
        } catch (e: Exception) {
            throw SettingsFormatException("设置文件格式损坏或含未知字段", e)
        }

        if (dto.schemaVersion != CURRENT_SCHEMA_VERSION) {
            throw SettingsFormatException("不支持的设置文件版本：${dto.schemaVersion}")
        }

        val ziHourRule = ZiHourRule.entries.firstOrNull { it.name == dto.ziHourRule }
            ?: throw SettingsFormatException("未知的子时换日规则：${dto.ziHourRule}")
        val fortuneStartMethod = FortuneStartMethod.entries.firstOrNull { it.name == dto.fortuneStartMethod }
            ?: throw SettingsFormatException("未知的起运算法：${dto.fortuneStartMethod}")
        val appearanceMode = AppearanceMode.entries.firstOrNull { it.name == dto.appearanceMode }
            ?: throw SettingsFormatException("未知的外观模式：${dto.appearanceMode}")
        // 校验历史视觉字段值：MIST_FROST / SONG_PORCELAIN 均平滑回退为唯一宋瓷方案，非法未知值仍拒读保护原文件。
        if (VisualStyle.entries.none { it.name == dto.visualStyle }) {
            throw SettingsFormatException("未知的视觉风格：${dto.visualStyle}")
        }

        return AppSettings(
            ziHourRule = ziHourRule,
            fortuneStartMethod = fortuneStartMethod,
            appearanceMode = appearanceMode,
        )
    }
}
