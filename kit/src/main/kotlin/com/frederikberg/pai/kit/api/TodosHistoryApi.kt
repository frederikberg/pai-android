package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.TodoChangesAnswer
import com.frederikberg.pai.kit.net.ApiClient

/** The changes of one todo the person may see, newest first, with what each wrote; [beforeSeq] asks for older ones. */
suspend fun ApiClient.getTodoChanges(
    todoId: String,
    beforeSeq: Long? = null,
): TodoChangesAnswer =
    send(
        TodoChangesAnswer.serializer(),
        "/todos/changes",
        query =
            listOfNotNull(
                "todo" to todoId,
                "events" to "true",
                "limit" to "30",
                beforeSeq?.let { "before_seq" to it.toString() },
            ),
    )
