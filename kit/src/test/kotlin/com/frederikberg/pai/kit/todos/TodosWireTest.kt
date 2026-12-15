package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.net.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodosWireTest {
    @Test
    fun theFixtureAnswersDecodeIntoTheModels() {
        val me = ContractJson.decodeFromString(TodosMe.serializer(), TodosFixtures.routes.getValue("GET /api/todos/me"))
        assertEquals(listOf("Personal", "Household"), me.lists.map { it.name })
        assertTrue(me.lists.all { it.canWrite })
        // The agenda view needs a screen of its own, so only the plain ones are offered.
        assertEquals(listOf("Today"), TodoRows.drawableViews(me.views).map { it.name })
        val page =
            ContractJson.decodeFromString(
                TodoQueryAnswer.serializer(),
                TodosFixtures.routes.getValue("POST /api/todos/query"),
            )
        assertEquals(TodoStatus.Open, page.todos.first().status)
        assertEquals(
            "2026-12-12",
            page.todos
                .first()
                .whenDay
                ?.date,
        )
        ContractJson.decodeFromString(
            TodoApplyResult.serializer(),
            TodosFixtures.routes.getValue("POST /api/todos/apply"),
        )
    }

    @Test
    fun aTodosRefusalOfTheRequestDoesNotEndTheSession() {
        val body = """{"error":"role","message":"You may only read this list."}""".toByteArray()
        val error = ApiError.from(403, body)
        assertEquals("You may only read this list.", error.userMessage)
        assertFalse(error.isAuthenticationFailure)
        assertTrue(error.isForbidden)
        assertEquals("role", (error as ApiError.Detail).code)
    }
}
