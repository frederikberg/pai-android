package com.frederikberg.pai.todos

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.e2e.E2EKey
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.todos.TodoPage
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class TodosScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val me =
        ContractJson.decodeFromString(
            TodosMe.serializer(),
            TodosFixtures.routes.getValue("GET /api/todos/me"),
        )
    private val answer =
        ContractJson.decodeFromString(
            TodoQueryAnswer.serializer(),
            TodosFixtures.routes.getValue("POST /api/todos/query"),
        )
    private val page = TodoPage(answer.todos, answer.groups, answer.total, loaded = true)
    private val today = LocalDate.of(2026, 12, 12)
    private val calls = mutableListOf<String>()

    private fun showPage(
        state: TodosState = TodosState(me = me),
        canAdd: Boolean = true,
        draft: String = "",
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TodosPageScreen(
                    ui =
                        TodosPageUi(
                            title = "Personal",
                            sections = TodoRows.sections(page, state, "l/1"),
                            loaded = true,
                            failed = false,
                            hidden = 0,
                            queued = state.queued,
                            canAdd = canAdd,
                            readOnlyList = !canAdd,
                        ),
                    today = today,
                    draft = draft,
                    chips = emptyList(),
                    canTick = { row: TodoRow -> row.todo.id != TodosFixtures.TODO_PLANTS },
                    onDraft = { calls += "draft:$it" },
                    onAdd = { calls += "add" },
                    onTick = { calls += "tick:${it.todo.number}" },
                    onOpen = { calls += "open:${it.todo.number}" },
                    onRetry = { calls += "retry" },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun aRowShowsItsDayAndTagAndAPressOnItsTickOnlyTicks() {
        showPage()
        compose.onNodeWithTag(TodosTags.tick(TodosFixtures.TODO_BREAD)).performClick()
        assertEquals(listOf("tick:12"), calls)
        compose.onNodeWithTag(TodosTags.row(TodosFixtures.TODO_BREAD)).performClick()
        assertEquals(listOf("tick:12", "open:12"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-page.png")
    }

    @Test
    fun aTodoThePersonMayNotChangeHasNoUsableTick() {
        showPage()
        compose.onNodeWithTag(TodosTags.tick(TodosFixtures.TODO_PLANTS)).assertIsNotEnabled()
    }

    @Test
    fun theAddLineSendsWhatWasTyped() {
        showPage(draft = "Buy milk")
        compose.onNodeWithTag(TodosTags.ADD_SEND).performClick()
        compose.onNodeWithTag(TodosTags.ADD_FIELD).performTextInput("x")
        assertEquals("add", calls.first())
        assertTrue(
            "typing reports the new text",
            calls.last().let {
                it.startsWith("draft:") &&
                    it.contains("Buy milk") &&
                    it.contains("x")
            },
        )
    }

    @Test
    fun aListThePersonMayOnlyReadOffersNoAddLine() {
        showPage(canAdd = false)
        compose.onNodeWithTag(TodosTags.ADD_FIELD).assertDoesNotExist()
    }

    @Test
    fun browseOpensAListByItsKey() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TodosBrowseScreen(TodosState(me = me), { calls += it }, {}, {})
            }
        }
        compose.onNodeWithTag(TodosTags.page("l/${TodosFixtures.HOUSEHOLD}")).performClick()
        compose.onNodeWithTag(TodosTags.page("v/${TodosFixtures.VIEW_TODAY}")).performClick()
        assertEquals(listOf("l/${TodosFixtures.HOUSEHOLD}", "v/${TodosFixtures.VIEW_TODAY}"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-browse.png")
    }

    // ---- encrypted todos

    private val key = E2EKey.create()
    private val bread = page.todos.first { it.id == TodosFixtures.TODO_BREAD }
    private val secret =
        bread.copy(
            title = "Encrypted todo",
            body = "",
            sealedTitle = key.sealField("title", "Call the dentist"),
            sealedBody = key.sealField("body", "Ask about the crown."),
        )

    private fun opened(vararg todos: Todo) =
        todos
            .flatMap {
                listOfNotNull(
                    it.sealedTitle?.let { e ->
                        e to "title"
                    },
                    it.sealedBody?.let { e -> e to "body" },
                )
            }.associate { (envelope, field) -> envelope to key.openField(field, envelope)!! }

    private fun showSheet(state: TodosState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TodoSheet(
                    state = state,
                    ref = "12",
                    listName = { "Personal" },
                    canWrite = { true },
                    canChange = { true },
                    today = today,
                    draft = "",
                    chips = emptyList(),
                    onDraft = {},
                    onAddSubtask = {},
                    onTick = {},
                    onRename = { _, title -> calls += "rename:$title" },
                    onOpenChild = {},
                    onDismiss = {},
                    encryptable = { true },
                    encryptNew = false,
                    onSetEncrypted = { _, on -> calls += "encrypt:$on" },
                    onOpenEncryption = { calls += "settings" },
                )
            }
        }
    }

    @Test
    fun anEncryptedTodoOpenedWithTheKeyReadsItsWordsAndAsksBeforeTurningEncryptionOff() {
        showSheet(
            TodosState(
                me = me,
                details = mapOf("12" to TodoDetail(secret)),
                keyOnPhone = true,
                opened = opened(secret),
            ),
        )
        compose.onNodeWithText("Call the dentist").assertExists()
        compose.onNodeWithText("Ask about the crown.").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-sheet-encrypted.png")
        compose.onNodeWithTag(TodosTags.ENCRYPT_SWITCH, useUnmergedTree = true).performClick()
        assertEquals("turning it off asks first", emptyList<String>(), calls)
        compose.onNodeWithTag(TodosTags.DECRYPT_CONFIRM).performClick()
        assertEquals(listOf("encrypt:false"), calls)
    }

    @Test
    fun anEncryptedTodoWithoutTheKeyCannotBeEditedAndSaysWhereTheKeyGoes() {
        showSheet(TodosState(me = me, details = mapOf("12" to TodoDetail(secret))))
        compose.onNodeWithText("Encrypted todo").assertExists()
        compose.onNodeWithText("Edit the title").assertDoesNotExist()
        compose.onNodeWithTag(TodosTags.ENCRYPT_ROW).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-sheet-locked.png")
        compose.onNodeWithText("Open Encryption settings").performClick()
        assertEquals(listOf("settings"), calls)
    }

    @Test
    fun encryptingATodoInTheClearIsOneSwitch() {
        showSheet(TodosState(me = me, details = mapOf("12" to TodoDetail(bread)), keyOnPhone = true))
        compose.onNodeWithTag(TodosTags.ENCRYPT_SWITCH, useUnmergedTree = true).performClick()
        assertEquals(listOf("encrypt:true"), calls)
    }

    @Test
    fun encryptedRowsShowTheirLockAndTheAddLineSaysItEncrypts() {
        val encryptedPage = TodoPage(page.todos + secret.copy(id = "s1", number = 20), loaded = true)
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TodosPageScreen(
                    ui =
                        TodosPageUi(
                            title = "Personal",
                            sections =
                                TodoRows.sections(
                                    encryptedPage,
                                    TodosState(me = me, keyOnPhone = true, opened = opened(secret)),
                                    "l/1",
                                ),
                            loaded = true,
                            failed = false,
                            hidden = 0,
                            queued = 0,
                            canAdd = true,
                            readOnlyList = false,
                            encryptNew = true,
                        ),
                    today = today,
                    draft = "",
                    chips = emptyList(),
                    canTick = { true },
                    onDraft = {},
                    onAdd = {},
                    onTick = {},
                    onOpen = {},
                    onRetry = {},
                    onBack = {},
                    onEncryptNew = { calls += "toggle" },
                )
            }
        }
        compose.onNodeWithText("Call the dentist").assertExists()
        compose.onNodeWithText("Add an encrypted todo").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-page-encrypted.png")
        compose.onNodeWithTag(TodosTags.ENCRYPT_NEW).performClick()
        assertEquals(listOf("toggle"), calls)
    }
}
