package com.movtery.zalithlauncher.viewmodel

data class Sponsor(
    val id: String? = null,
    val name: String? = null,
    val plan: SponsorPlan? = null,
    val avatarUrl: String? = null,
    val time: Long = 0L,
    val price: Double = 0.0,
    val totalAmount: Double = 0.0,
    val showAmount: Boolean = true,
    val none: Boolean = false
)

data class SponsorUser(
    val id: String? = null,
    val name: String? = null,
    val plan: SponsorPlan? = null,
    val time: Long = 0L
)

enum class SponsorPlan {
    FREE,
    BRONZE,
    SILVER,
    GOLD,
    DIAMOND,
    NONE
}

