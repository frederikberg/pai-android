package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.kit.net.ApiClient
import kotlin.math.ceil
import kotlin.math.max

/** A guest's share of the month's ultra-fast. Only a guest asks: the owner's answer to the same route is another shape. */
suspend fun ApiClient.getGuestCredit(): GuestCredit = send(GuestCredit.serializer(), "/usage/credit")

/** Rounded up, so "0% left" only ever means nothing is left. */
val GuestCreditShare.percentLeft: Int get() = max(0, ceil(100 - percent).toInt())
