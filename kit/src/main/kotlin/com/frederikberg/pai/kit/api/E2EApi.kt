package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.E2EKeyRow
import com.frederikberg.pai.contract.E2EKeyUpload
import com.frederikberg.pai.kit.net.ApiClient

/** The caller's encryption key; a 404 while they have none. */
suspend fun ApiClient.getE2EKey(): E2EKeyRow = send(E2EKeyRow.serializer(), "/e2e/key")

/** Stores the caller's key once: the same three values again are a retry, another key while one exists a 409. */
suspend fun ApiClient.putE2EKey(upload: E2EKeyUpload): E2EKeyRow =
    send(E2EKeyRow.serializer(), "/e2e/key", method = "PUT", body = encode(E2EKeyUpload.serializer(), upload))
