package io.github.etherealvoyage.bazi.core.model

// 月份固定用正数，闰月另存标志；不要把历法库的负月份约定带入原始输入。
data class LunarDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val leapMonth: Boolean,
)
