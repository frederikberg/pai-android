package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.kit.net.ApiClient

/** The caller's identity, role and namespaces. */
suspend fun ApiClient.getMe(): MeResponse = send(MeResponse.serializer(), "/me")
