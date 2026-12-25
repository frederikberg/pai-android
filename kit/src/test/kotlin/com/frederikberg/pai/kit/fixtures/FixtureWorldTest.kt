package com.frederikberg.pai.kit.fixtures

import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.kit.api.ReadTarget
import com.frederikberg.pai.kit.api.applyTodoChange
import com.frederikberg.pai.kit.api.getNotificationSummary
import com.frederikberg.pai.kit.api.getTodo
import com.frederikberg.pai.kit.api.listMessages
import com.frederikberg.pai.kit.api.listNotifications
import com.frederikberg.pai.kit.api.markNotificationsRead
import com.frederikberg.pai.kit.api.postMessage
import com.frederikberg.pai.kit.api.queryTodos
import com.frederikberg.pai.kit.api.undoTodoChange
import com.frederikberg.pai.kit.composer.fixtureApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sample server remembers what a run writes, as the real one would. */
class FixtureWorldTest {
    private val api = fixtureApi(Fixtures.interceptor(FixtureWorld()))

    private suspend fun titles(list: String) =
        api.queryTodos(TodoQueryRequest(q = "list:$list")).todos.map { it.title }

    private fun op(vararg fields: Pair<String, String>) =
        buildJsonObject { fields.forEach { (name, value) -> put(name, value) } }

    @Test
    fun aNewTodoStaysATickHoldsAndUndoTakesItBack() =
        runBlocking {
            val list = TodosFixtures.PERSONAL
            val create = op("op" to "todo.create", "id" to "new-1", "title" to "Kerzen kaufen", "list" to list)
            api.applyTodoChange(TodoChangeRequest("c1", listOf(create)))
            assertTrue("Kerzen kaufen" in titles(list))

            api.applyTodoChange(TodoChangeRequest("c2", listOf(op("op" to "todo.complete", "todo" to "new-1"))))
            assertTrue("Kerzen kaufen" !in titles(list))

            api.undoTodoChange("c2", "u1")
            assertTrue("Kerzen kaufen" in titles(list))
            assertEquals("Kerzen kaufen", api.getTodo("new-1").todo.title)
        }

    @Test
    fun whatIsMarkedReadLeavesEveryCount() =
        runBlocking {
            val before = api.listNotifications()

            val marked = api.markNotificationsRead(ReadTarget.All(channel = "todos"))

            val after = api.listNotifications()
            assertEquals(before.unread - marked.marked, after.unread)
            assertEquals(after.unread, api.getNotificationSummary().unread)
            assertEquals(after.unread, after.notifications.count { it.readAt == null })
        }

    @Test
    fun aSentMessageIsInTheConversationAndASecondSendOfItIsNot() =
        runBlocking {
            repeat(2) { api.postMessage("client-1", "Noch eine Frage", sessionId = Fixtures.SESSION_CLOSED) }

            val said = api.listMessages(Fixtures.SESSION_CLOSED).mapNotNull { it.content }

            assertEquals(1, said.count { it == "Noch eine Frage" })
        }
}
