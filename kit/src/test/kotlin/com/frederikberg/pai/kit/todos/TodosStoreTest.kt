@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodayAnswer
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoBlob
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoComposeAnswer
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoEventsAnswer
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.e2e.E2EKey
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodosStoreTest {
    private val bread = Todo(id = "t1", number = 12, title = "Buy bread", listId = "l1")

    private class FakeRemote : TodosRemote {
        var todos = listOf<Todo>()
        val sent = mutableListOf<TodoChangeRequest>()
        var failApply: ApiError? = null
        var refuseTodo: String? = null
        var failParse = false
        var applies = 0
        var parses = 0

        override suspend fun me() =
            TodosMe(lists = listOf(TodoList("l1", "Personal", role = "owner")), seq = 5)

        override suspend fun query(request: TodoQueryRequest) = TodoQueryAnswer(todos = todos, total = todos.size)

        override suspend fun runView(
            id: String,
            cursor: String?,
        ) = TodoQueryAnswer(todos = todos, total = todos.size)

        var desk = TodayAnswer()

        override suspend fun today() = desk

        var composed = TodoComposeAnswer()

        override suspend fun compose(
            text: String,
            list: String?,
        ) = composed

        override suspend fun putBlob(
            bytes: ByteArray,
            contentType: String,
        ) = TodoBlob("sha")

        override suspend fun detail(ref: String) = TodoDetail(todos.first())

        override suspend fun apply(change: TodoChangeRequest): TodoApplyResult {
            applies++
            if (refuseTodo != null && change.ops.any { (it["todo"] as? JsonPrimitive)?.content == refuseTodo }) {
                throw ApiError.Detail("You may only read this list.", 403, "role")
            }
            failApply?.let { throw it }
            sent += change
            return TodoApplyResult(applied = change.ops.size)
        }

        val undone = mutableListOf<String>()

        override suspend fun undo(
            changeId: String,
            undoId: String,
        ): TodoApplyResult {
            undone += changeId
            return TodoApplyResult(applied = 1)
        }

        override suspend fun parse(
            text: String,
            list: String?,
        ): TodoParseAnswer {
            parses++
            if (failParse) throw ApiError.Transport("offline")
            return TodoParseAnswer(
                title = text.substringBefore(" #"),
                createOp =
                    buildJsonObject {
                        put("op", "todo.create")
                        put("title", text.substringBefore(" #"))
                        put("id", "placeholder")
                    },
            )
        }

        override suspend fun events(
            after: Long,
            wait: Int,
        ) = TodoEventsAnswer(head = after)
    }

    private class Rig(
        val remote: FakeRemote,
        val files: InMemoryDiskStore,
        val store: TodosStore,
        val job: Job,
    )

    private fun TestScope.rig(
        remote: FakeRemote = FakeRemote(),
        files: InMemoryDiskStore = InMemoryDiskStore(),
        key: StateFlow<E2EKey?> = MutableStateFlow(null),
    ): Rig {
        val job = Job()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job)
        var n = 0
        val store =
            TodosStore(
                remote,
                scope,
                files,
                InMemoryDiskStore(),
                MutableStateFlow(true),
                io = StandardTestDispatcher(testScheduler),
                newId = { "id${++n}" },
                key = key,
            )
        runCurrent()
        return Rig(remote, files, store, job)
    }

    @Test
    fun aTickShowsAtOnceAndGoesOutAsOneChange() =
        runTest {
            val rig = rig()
            rig.remote.todos = listOf(bread)
            rig.store.complete(bread)
            val row = TodoRows.rowOf(bread, rig.store.state.value)
            assertTrue("drawn done before the server answered", row.done)
            runCurrent()
            val op =
                rig.remote.sent
                    .single()
                    .ops
                    .single()
            assertEquals("todo.complete", (op["op"] as JsonPrimitive).content)
            assertEquals("t1", (op["todo"] as JsonPrimitive).content)
            assertEquals(0, rig.store.state.value.queued)
            rig.job.cancel()
        }

    @Test
    fun tickedRowsStayInPlaceUntilTheGraceAfterTheLastTickEnds() =
        runTest {
            val rig = rig()
            val (a, b, c) = listOf("a", "b", "c").map { Todo(id = it, title = it.uppercase(), listId = "l1") }
            rig.remote.todos = listOf(a, b, c)
            rig.store.load("l/l1")

            fun shown() =
                TodoRows
                    .sections(rig.store.state.value.pages["l/l1"]!!, rig.store.state.value, "l/l1")
                    .flatMap { s -> s.rows.map { it.todo.id } }

            assertTrue(rig.store.pressTick(a) is TickPress.Done)
            runCurrent()
            rig.remote.todos = listOf(b, c)
            rig.store.load("l/l1")
            advanceTimeBy(2_000)
            assertTrue(rig.store.pressTick(b) is TickPress.Done)
            runCurrent()
            rig.remote.todos = listOf(c)
            rig.store.load("l/l1")
            advanceTimeBy(2_000)
            assertEquals("nothing moves during the grace", listOf("a", "b", "c"), shown())
            assertTrue(TodoRows.rowOf(a, rig.store.state.value).done)

            advanceTimeBy(1_100)
            runCurrent()
            assertEquals("every ticked row leaves at once", listOf("c"), shown())
            assertTrue(
                rig.store.state.value.ticked
                    .isEmpty(),
            )
            rig.job.cancel()
        }

    @Test
    fun aSecondPressOnARepeatingTodoUndoesItsTick() =
        runTest {
            val rig = rig()
            val daily = bread.copy(repeat = buildJsonObject { put("mode", "schedule") })
            rig.remote.todos = listOf(daily)
            val tick = rig.store.pressTick(daily) as TickPress.Done
            runCurrent()
            // The server moved it to its next day: open again, drawn ticked for the grace.
            assertEquals(TickPress.Undone, rig.store.pressTick(daily))
            runCurrent()
            assertEquals(listOf(tick.changeId), rig.remote.undone)
            assertEquals("no second tick was sent", 1, rig.remote.sent.size)
            rig.job.cancel()
        }

    @Test
    fun aRefusalTakesTheTickBackAndSaysWhy() =
        runTest {
            val rig = rig()
            rig.remote.failApply = ApiError.Detail("You may only read this list.", 403, "role")
            rig.store.complete(bread)
            runCurrent()
            val state = rig.store.state.value
            assertFalse(TodoRows.rowOf(bread, state).done)
            assertEquals("You may only read this list.", state.notice)
            assertEquals(0, state.queued)
            rig.job.cancel()
        }

    @Test
    fun aRefusedTickIsTakenBackWhileOtherChangesStillWait() =
        runTest {
            val rig = rig()
            val other = bread.copy(id = "t2", number = 13)
            rig.remote.refuseTodo = "t1"
            rig.store.complete(bread)
            rig.store.complete(other)
            rig.remote.failApply = ApiError.Transport("offline")
            runCurrent()
            val state = rig.store.state.value
            assertEquals(1, state.queued)
            assertFalse("the refused tick is not drawn", TodoRows.rowOf(bread, state).done)
            assertTrue("the waiting tick still is", TodoRows.rowOf(other, state).done)
            rig.job.cancel()
        }

    @Test
    fun aChangeThatCouldNotBeSentWaitsAndGoesOutOnceWithItsFirstId() =
        runTest {
            val rig = rig()
            rig.remote.failApply = ApiError.Transport("offline")
            rig.store.complete(bread)
            runCurrent()
            assertEquals(1, rig.store.state.value.queued)
            assertTrue(
                "the queue is on disk",
                rig.files.read(
                    "todos-outbox",
                    kotlinx.serialization.json.JsonElement
                        .serializer(),
                ) != null,
            )
            rig.remote.failApply = null
            advanceTimeBy(3_100)
            runCurrent()
            assertEquals(1, rig.remote.sent.size)
            assertEquals(0, rig.store.state.value.queued)
            assertNull(
                rig.files.read(
                    "todos-outbox",
                    kotlinx.serialization.json.JsonElement
                        .serializer(),
                ),
            )
            rig.job.cancel()
        }

    @Test
    fun aQueueLeftByAnEarlierRunIsSentByTheNextOne() =
        runTest {
            val files = InMemoryDiskStore()
            val first = rig(FakeRemote().also { it.failApply = ApiError.Transport("offline") }, files)
            first.store.complete(bread)
            runCurrent()
            first.job.cancel()
            val second = rig(files = files)
            runCurrent()
            assertEquals(
                "todo.complete",
                (
                    second.remote.sent
                        .single()
                        .ops
                        .single()["op"] as JsonPrimitive
                ).content,
            )
            second.job.cancel()
        }

    @Test
    fun anAddUsesWhatTheServerReadAndKeepsItsOwnIdAndList() =
        runTest {
            val rig = rig()
            rig.store.add("Buy milk #errands", "l1", null, "l/l1")
            val pending =
                rig.store.state.value.pending
                    .single()
            assertEquals("Buy milk", pending.title)
            runCurrent()
            val op =
                rig.remote.sent
                    .single()
                    .ops
                    .single()
            assertEquals("id1", (op["id"] as JsonPrimitive).content)
            assertEquals("l1", (op["list"] as JsonPrimitive).content)
            assertEquals("Buy milk", (op["title"] as JsonPrimitive).content)
            rig.job.cancel()
        }

    @Test
    fun anAddWithoutAServerReadingKeepsTheTitleAsTyped() =
        runTest {
            val rig = rig()
            rig.remote.failParse = true
            rig.store.add("Buy milk #errands", null, "t1", null)
            runCurrent()
            val op =
                rig.remote.sent
                    .single()
                    .ops
                    .single()
            assertEquals("Buy milk #errands", (op["title"] as JsonPrimitive).content)
            assertEquals("t1", (op["parent"] as JsonPrimitive).content)
            assertNotNull(op["id"])
            rig.job.cancel()
        }

    @Test
    fun aRowAddedHereIsDrawnOnItsPageUntilTheServerShowsItBack() =
        runTest {
            val rig = rig()
            rig.remote.failApply = ApiError.Transport("offline")
            rig.store.add("Call Sam", "l1", null, "l/l1")
            runCurrent()
            val page =
                com.frederikberg.pai.kit.todos
                    .TodoPage(loaded = true)
            val rows = TodoRows.sections(page, rig.store.state.value, "l/l1").flatMap { it.rows }
            assertEquals(listOf("Call Sam"), rows.map { it.title })
            assertTrue(rows.single().pending)
            assertTrue(TodoRows.sections(page, rig.store.state.value, "l/other").flatMap { it.rows }.isEmpty())
            rig.job.cancel()
        }

    @Test
    fun aSubtaskWhoseParentMatchedIsReachedThroughTheParent() {
        val parent = bread.copy(id = "p", childrenOpen = 1, childrenTotal = 1)
        val child = bread.copy(id = "c", parentId = "p", depth = 1)
        val context = bread.copy(id = "x", context = true)
        val page =
            com.frederikberg.pai.kit.todos
                .TodoPage(listOf(context, parent, child), loaded = true)
        val rows = TodoRows.sections(page, TodosState(), null).flatMap { it.rows }
        assertEquals(listOf("p"), rows.map { it.todo.id })
    }

    @Test
    fun aTickedTodoStaysDoneWhileTheServerStillSaysOpen() {
        val state = TodosState(drawn = listOf(DrawnChange("c1", listOf(TodoOps.complete("t1")))))
        assertTrue(TodoRows.rowOf(bread, state).done)
    }

    @Test
    fun aBusyServerKeepsTheChangeQueuedAndItIsSentAgain() =
        runTest {
            val rig = rig()
            rig.remote.failApply = ApiError.Detail("Too many requests", 429)
            rig.store.complete(bread)
            runCurrent()
            assertEquals("kept for another try", 1, rig.store.state.value.queued)
            assertNull("no refusal is told", rig.store.state.value.notice)
            rig.remote.failApply = null
            advanceTimeBy(3_100)
            runCurrent()
            assertEquals(0, rig.store.state.value.queued)
            assertEquals(
                "todo.complete",
                rig.remote.sent
                    .single()
                    .op()
                    .text("op"),
            )
            rig.job.cancel()
        }

    // ---- encrypted todos

    private val personKey = E2EKey.create()

    private fun sealed(
        title: String,
        body: String? = null,
    ) = bread.copy(
        title = TodosStore.ENCRYPTED_TITLE,
        body = "",
        sealedTitle = personKey.sealField("title", title),
        sealedBody = body?.let { personKey.sealField("body", it) },
    )

    private fun TodoChangeRequest.op() = ops.single()

    private fun kotlinx.serialization.json.JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.content

    @Test
    fun anEncryptedTodoReadsItsWordsOnlyWithTheKey() =
        runTest {
            val key = MutableStateFlow<E2EKey?>(null)
            val rig = rig(key = key)
            val secret = sealed("Call the dentist", "Ask about the crown")
            rig.remote.todos = listOf(secret)
            rig.store.load("l/l1")
            rig.store.loadDetail("12")
            val locked = TodoRows.rowOf(secret, rig.store.state.value)
            assertTrue(locked.locked)
            assertEquals(TodosStore.ENCRYPTED_TITLE, locked.title)

            key.value = personKey
            runCurrent()
            val state = rig.store.state.value
            val row = TodoRows.rowOf(secret, state)
            assertFalse(row.locked)
            assertTrue(row.encrypted)
            assertEquals("Call the dentist", row.title)
            assertEquals("Ask about the crown", TodoRows.bodyOf(secret, state))

            key.value = null
            runCurrent()
            assertTrue("removing the key closes what it opened", TodoRows.rowOf(secret, rig.store.state.value).locked)
            rig.job.cancel()
        }

    @Test
    fun renamingAnEncryptedTodoSendsOnlyTheSealedTitle() =
        runTest {
            val rig = rig(key = MutableStateFlow(personKey))
            val secret = sealed("Call the dentist")
            rig.remote.todos = listOf(secret)
            rig.store.load("l/l1")
            rig.store.rename(secret, "Call the dentist on Monday")
            runCurrent()
            val change = rig.remote.sent.single()
            val set = change.op()["set"] as kotlinx.serialization.json.JsonObject
            assertNull("the new title never travels in the clear", set["title"])
            assertEquals("Call the dentist on Monday", personKey.openField("title", set.text("sealed_title")!!))
            assertFalse(change.summary.orEmpty().contains("dentist"))
            rig.job.cancel()
        }

    @Test
    fun aTodoThisPhoneCannotOpenIsNeitherRenamedNorDecrypted() =
        runTest {
            val rig = rig(key = MutableStateFlow(E2EKey.create()))
            val secret = sealed("Call the dentist")
            rig.remote.todos = listOf(secret)
            rig.store.load("l/l1")
            rig.store.rename(secret, "Something else")
            assertNull(rig.store.setEncrypted(secret, on = false))
            runCurrent()
            assertTrue(rig.remote.sent.isEmpty())
            rig.job.cancel()
        }

    @Test
    fun aDescriptionThePhoneDoesNotHoldIsNeverSentBackEmpty() =
        runTest {
            val rig = rig(key = MutableStateFlow(personKey))
            val unreadable = sealed("Call the dentist", "Ask about the crown")
            val damaged = unreadable.copy(sealedBody = E2EKey.create().sealField("body", "Ask about the crown"))
            val listRow = bread.copy(bodyPreview = "Wholemeal")
            rig.remote.todos = listOf(damaged, listRow)
            rig.store.load("l/l1")
            assertNull("title opens, description does not", rig.store.setEncrypted(damaged, on = false))
            assertNull("a list row carries only a preview", rig.store.setEncrypted(listRow, on = true))
            runCurrent()
            assertTrue(rig.remote.sent.isEmpty())
            rig.job.cancel()
        }

    @Test
    fun encryptingSealsTitleAndDescriptionAndDecryptingSendsThemBack() =
        runTest {
            val rig = rig(key = MutableStateFlow(personKey))
            rig.remote.todos = listOf(bread)
            rig.store.load("l/l1")
            assertNotNull(rig.store.setEncrypted(bread.copy(body = "Wholemeal"), on = true))
            assertTrue("drawn encrypted at once", TodoRows.rowOf(bread, rig.store.state.value).encrypted)
            runCurrent()
            val encrypt = rig.remote.sent.single()
            assertEquals("todo.encrypt", encrypt.op().text("op"))
            assertEquals("Buy bread", personKey.openField("title", encrypt.op().text("sealed_title")!!))
            assertEquals("Wholemeal", personKey.openField("body", encrypt.op().text("sealed_body")!!))
            assertFalse(encrypt.summary.orEmpty().contains("bread"))

            val secret = sealed("Buy bread", "Wholemeal")
            rig.remote.todos = listOf(secret)
            rig.store.load("l/l1")
            rig.store.setEncrypted(secret, on = false)
            runCurrent()
            val decrypt =
                rig.remote.sent
                    .last()
                    .op()
            assertEquals("todo.decrypt", decrypt.text("op"))
            assertEquals("Buy bread", decrypt.text("title"))
            assertEquals("Wholemeal", decrypt.text("body"))
            rig.job.cancel()
        }

    @Test
    fun anEncryptedAddNeverShowsItsLineToTheServer() =
        runTest {
            val rig = rig(key = MutableStateFlow(personKey))
            rig.store.add("Surprise party for Sam #private", "l1", null, "l/l1", encrypt = true)
            assertEquals(
                "Surprise party for Sam #private",
                rig.store.state.value.pending
                    .single()
                    .title,
            )
            runCurrent()
            assertEquals("the line was not sent to be read", 0, rig.remote.parses)
            val change = rig.remote.sent.single()
            val op = change.op()
            assertEquals(TodosStore.ENCRYPTED_TITLE, op.text("title"))
            assertEquals("Surprise party for Sam #private", personKey.openField("title", op.text("sealed_title")!!))
            assertFalse(change.toString().contains("Sam"))
            rig.job.cancel()
        }

    @Test
    fun tickingAnEncryptedTodoNamesItByThePlaceholder() =
        runTest {
            val rig = rig(key = MutableStateFlow(personKey))
            rig.remote.todos = listOf(bread)
            rig.store.setEncrypted(bread, on = true)
            rig.store.complete(bread)
            runCurrent()
            assertTrue(rig.remote.sent.none { it.summary.orEmpty().contains("bread") })
            rig.job.cancel()
        }
}
