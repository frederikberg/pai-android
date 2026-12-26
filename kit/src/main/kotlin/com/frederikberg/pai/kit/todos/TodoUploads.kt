package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A file on its way to a todo: its bytes go first, then the todo names them. */
class TodoUpload(
    val id: String,
    val todo: Todo,
    val name: String,
    val contentType: String,
    val bytes: ByteArray,
    /** It did not get there; [TodoUploads.retry] sends it again. */
    val failed: Boolean = false,
)

/**
 * The files being added to todos, shown from the moment they are chosen. One that did not get through stays with its
 * bytes for another try, for as long as the app runs.
 */
class TodoUploads(
    private val store: TodosStore,
    private val scope: CoroutineScope,
) {
    private val _waiting = MutableStateFlow<List<TodoUpload>>(emptyList())
    val waiting: StateFlow<List<TodoUpload>> = _waiting.asStateFlow()

    fun add(
        todo: Todo,
        name: String,
        contentType: String,
        bytes: ByteArray,
    ) {
        val upload = TodoUpload(store.newId(), todo, name, contentType, bytes)
        _waiting.update { it + upload }
        send(upload)
    }

    fun retry(id: String) {
        val upload = _waiting.value.firstOrNull { it.id == id && it.failed } ?: return
        val again = TodoUpload(upload.id, upload.todo, upload.name, upload.contentType, upload.bytes)
        _waiting.update { all -> all.map { if (it.id == id) again else it } }
        send(again)
    }

    fun forget(id: String) = _waiting.update { all -> all.filterNot { it.id == id } }

    private fun send(upload: TodoUpload) {
        scope.launch {
            val blob = store.upload(upload.bytes, upload.contentType)
            if (blob != null) {
                store.attach(upload.todo, upload.name, blob)
                forget(upload.id)
            } else {
                val failed =
                    TodoUpload(upload.id, upload.todo, upload.name, upload.contentType, upload.bytes, failed = true)
                _waiting.update { all -> all.map { if (it.id == upload.id) failed else it } }
            }
        }
    }
}
