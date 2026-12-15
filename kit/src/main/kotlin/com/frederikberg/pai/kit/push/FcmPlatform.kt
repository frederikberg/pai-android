package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.net.ApiClient

/** What only the phone can do for Google's push service: hand out this install's token, and drop it. */
interface FcmPlatform {
    /** This install's push token, or null when Google's service cannot provide one right now. */
    suspend fun token(): String?

    /** Invalidates the current token, so a ticket issued for it can never deliver again. Fire and forget. */
    fun forgetToken()
}

/** Builds without Google's project configuration have no token to give. */
object NoFcm : FcmPlatform {
    override suspend fun token(): String? = null

    override fun forgetToken() = Unit
}

/** Removes a registration made through a helper app, so a phone that moves to Google's service never holds two. */
interface HelperAppCleanup {
    /** True when a helper-app registration existed and has been removed. */
    suspend fun remove(api: ApiClient): Boolean
}
