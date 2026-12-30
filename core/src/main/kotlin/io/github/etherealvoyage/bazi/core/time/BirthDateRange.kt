package io.github.etherealvoyage.bazi.core.time

import java.time.LocalDate

// 限制的是转换后的公历日期，含首尾；避开 1582 改历错位并覆盖明末清代命例与现代儿童百年大运。
internal object BirthDateRange {
    val first: LocalDate = LocalDate.of(1600, 1, 1)
    val last: LocalDate = LocalDate.of(2200, 12, 31)

    operator fun contains(date: LocalDate): Boolean = date >= first && date <= last
}
