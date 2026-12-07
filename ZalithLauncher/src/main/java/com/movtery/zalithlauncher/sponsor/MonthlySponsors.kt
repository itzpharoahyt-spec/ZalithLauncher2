package com.movtery.zalithlauncher.sponsor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MonthlySponsors(
    @SerialName("sponsors")
    val sponsors: List<Sponsor> = emptyList(),
    @SerialName("lastMonth")
    val lastMonth: LastMonthSponsors? = null
)

@Serializable
data class LastMonthSponsors(
    @SerialName("month")
    val month: String,
    @SerialName("list")
    val list: List<Sponsor> = emptyList()
)

@Serializable
data class Sponsor(
    @SerialName("name")
    val name: String,
    @SerialName("plan")
    val plan: String = "",
    @SerialName("avatar")
    val avatar: String? = null,
    @SerialName("effect")
    val effect: String? = null
)

enum class SponsorPlanEffect {
    LAPIS, RED_CAT_HAT, GOLDEN_TOKEN, EMERALD
}

// SharedPreferences ya local storage wrapper ke liye safe implementation
object SponsorPrefs {
    var lastReportMonth: String
        get() = "" // Apne project ke actual MMKV/SharedPreferences implementation se replace kar sakte ho
        set(value) {}
}
