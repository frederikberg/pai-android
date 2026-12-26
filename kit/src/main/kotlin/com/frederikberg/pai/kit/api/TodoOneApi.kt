package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RawBody
import java.net.URLEncoder

/** The bytes of a todo's file. */
suspend fun ApiClient.getTodoAttachment(id: String): RawBody =
    sendRaw("/todos/attachments/" + URLEncoder.encode(id, "UTF-8"))
