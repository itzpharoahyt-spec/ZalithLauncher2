package com.movtery.zalithlauncher.ui.screens.main

import android.content.Context
import com.tencent.mmkv.MMKV

object CapeManager {

    private const val KEY_IS_SUBSCRIBED = "is_subscribed"

    // Subscription status save karne ke liye
    fun setSubscriptionStatus(context: Context, isSubscribed: Boolean) {
        val mmkv = MMKV.defaultMMKV()
        mmkv.encode(KEY_IS_SUBSCRIBED, isSubscribed)
    }

    // Check karne ke liye ki user ne subscribe kiya hai ya nahi
    fun isUserSubscribed(context: Context): Boolean {
        val mmkv = MMKV.defaultMMKV()
        return mmkv.decodeBool(KEY_IS_SUBSCRIBED, false)
    }

    // Cape texture path dene ke liye
    fun getActiveCapeTexture(context: Context): String? {
        return if (isUserSubscribed(context)) {
            "assets/capes/zen_branded_cape.png"
        } else {
            null
        }
    }
}
