package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.usage.percentUsedOf

/** A guest's share of the month's ultra-fast. Only a guest asks: the owner's answer to the same route is another shape. */
suspend fun ApiClient.getGuestCredit(): GuestCredit = send(GuestCredit.serializer(), "/usage/credit")

val GuestCreditShare.percentUsed: Int get() = percentUsedOf(percent)
