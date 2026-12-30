package io.github.etherealvoyage.bazi.core.time

import java.time.Duration
import java.time.Instant
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

// 采用 NOAA https://gml.noaa.gov/grad/solcalc/main.js 的均时差公式。
// 正值表示真太阳时领先平太阳时；浮点结果保留到纳秒不代表具有纳秒级天文精度。
internal object EquationOfTime {
    fun at(instant: Instant): Duration {
        // 输入是 UTC 绝对时刻；Unix 纪元换算儒略日，再以 J2000.0 为起点求儒略世纪。
        val julianDay = 2440587.5 + instant.epochSecond / 86400.0 + instant.nano / 86400000000000.0
        val centuries = (julianDay - 2451545.0) / 36525.0
        val rawLongitude = 280.46646 + centuries * (36000.76983 + centuries * 0.0003032)
        val meanLongitude = Math.toRadians((rawLongitude % 360.0 + 360.0) % 360.0)
        val meanAnomaly = Math.toRadians(357.52911 + centuries * (35999.05029 - 0.0001537 * centuries))
        val eccentricity = 0.016708634 - centuries * (0.000042037 + 0.0000001267 * centuries)
        val obliquitySeconds = 21.448 - centuries * (46.8150 + centuries * (0.00059 - centuries * 0.001813))
        val meanObliquity = 23.0 + (26.0 + obliquitySeconds / 60.0) / 60.0
        val obliquity = meanObliquity + 0.00256 * cos(Math.toRadians(125.04 - 1934.136 * centuries))
        val halfObliquityTangent = tan(Math.toRadians(obliquity) / 2.0)
        val tangentSquared = halfObliquityTangent * halfObliquityTangent
        val equationRadians = tangentSquared * sin(2.0 * meanLongitude) -
            2.0 * eccentricity * sin(meanAnomaly) +
            4.0 * eccentricity * tangentSquared * sin(meanAnomaly) * cos(2.0 * meanLongitude) -
            0.5 * tangentSquared * tangentSquared * sin(4.0 * meanLongitude) -
            1.25 * eccentricity * eccentricity * sin(2.0 * meanAnomaly)
        // 每角度对应 4 分钟即 240 秒；先保持细分精度，整秒量化统一留给历法适配边界。
        val equationSeconds = Math.toDegrees(equationRadians) * 240.0
        return Duration.ofNanos((equationSeconds * 1_000_000_000.0).roundToLong())
    }
}
