package com.frederikberg.pai.todos

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.e2e.E2EKey
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoPage
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.todos.page.TodosPageActions
import com.frederikberg.pai.todos.page.TodosPageScreen
import com.frederikberg.pai.todos.page.TodosPageUi
import com.frederikberg.pai.todos.sheet.TodoSheet
import com.frederikberg.pai.todos.sheet.TodoSheetActions
import com.frederikberg.pai.todos.sheet.TodoSheetUi
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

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

    private val look = TodoRowLook(today, LocalTime.NOON, TagColors(me.tags))

    private fun showPage(
        ui: (TodosPageUi) -> TodosPageUi = { it },
        state: TodosState = TodosState(me = me),
        page: TodoPage = this.page,
    ) {
        compose.setContent {
            PaiTheme {
                TodosPageScreen(
                    ui(
                        TodosPageUi(
                            "Personal",
                            sections = TodoRows.sections(page, state, null),
                            loaded = true,
                            canAdd = true,
                        ),
                    ),
                    look,
                    TodosPageActions(
                        onTick = { calls += "tick:${it.todo.number}" },
                        onOpen = { calls += "open:${it.todo.number}" },
                        onSelect = { calls += "select:${it?.todo?.number}" },
                        onAdd = { calls += "add" },
                    ),
                )
            }
        }
    }

    @Test
    fun aPressOnTheRingOnlyTicksAndOnTheRowOpens() {
        showPage()
        compose.onNodeWithTag(TodosTags.tick(TodosFixtures.TODO_BREAD)).performClick()
        assertEquals(listOf("tick:12"), calls)
        compose.onNodeWithTag(TodosTags.row(TodosFixtures.TODO_BREAD)).performClick()
        assertEquals(listOf("tick:12", "open:12"), calls)
    }

    @Test
    fun whileChoosingARowIsChosenInsteadOfOpenedAndNothingIsAdded() {
        showPage({ it.copy(selected = setOf(TodosFixtures.TODO_PLANTS)) })
        compose.onNodeWithTag(TodosTags.row(TodosFixtures.TODO_BREAD)).performClick()
        assertEquals(listOf("select:12"), calls)
        compose.onNodeWithTag(TodosTags.ADD).assertDoesNotExist()
        compose.onNodeWithTag(TodosTags.tick(TodosFixtures.TODO_BREAD)).assertDoesNotExist()
    }

    @Test
    fun aTodoThePersonMayNotChangeHasNoUsableTick() {
        showPage({ ui -> ui.copy(canChange = { it.todo.id != TodosFixtures.TODO_PLANTS }) })
        compose.onNodeWithTag(TodosTags.tick(TodosFixtures.TODO_PLANTS)).assertIsNotEnabled()
    }

    @Test
    fun aListThePersonMayOnlyReadOffersNoAdding() {
        showPage({ it.copy(canAdd = false, readOnlyList = true) })
        compose.onNodeWithTag(TodosTags.ADD).assertDoesNotExist()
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
        val row = TodoRows.rowOf(state.details.getValue("12").todo, state)
        compose.setContent {
            PaiTheme {
                TodoSheet(
                    TodoSheetUi(
                        row,
                        look,
                        body = TodoRows.bodyOf(row.todo, state),
                        list = me.lists.first { it.kind == "personal" },
                        keyOnPhone = state.keyOnPhone,
                    ),
                    failed = false,
                    TodoSheetActions(
                        onRename = { calls += "rename:$it" },
                        onAct = { calls += it.name },
                        onDescription = { calls += "description" },
                        onOpenEncryption = { calls += "settings" },
                    ),
                    addSubtask = null,
                )
            }
        }
    }

    @Test
    fun anEncryptedTodoOpenedWithTheKeyReadsItsWordsAndOffersToDecrypt() {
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
        compose.onNodeWithTag(TodosTags.SHEET_MORE).performClick()
        compose.onNodeWithTag(TodosTags.action("Encrypt")).assertDoesNotExist()
        compose.onNodeWithTag(TodosTags.action("Decrypt")).performClick()
        assertEquals(listOf("Decrypt"), calls)
    }

    @Test
    fun anEncryptedTodoWithoutTheKeyCannotBeEditedAndSaysWhereTheKeyGoes() {
        showSheet(TodosState(me = me, details = mapOf("12" to TodoDetail(secret))))
        compose.onNodeWithTag(TodosTags.TITLE).assert(hasSetTextAction().not())
        compose.onNodeWithTag(TodosTags.DESCRIPTION).assertDoesNotExist()
        compose.onNodeWithText("Open Encryption settings").performClick()
        assertEquals(listOf("settings"), calls)
    }

    @Test
    fun aTitleIsSavedOnceByReturnAndAnEmptiedOneIsNot() {
        showSheet(TodosState(me = me, details = mapOf("12" to TodoDetail(bread))))
        val title = compose.onNodeWithTag(TodosTags.TITLE)
        title.performTextReplacement("Brot und Butter")
        title.performImeAction()
        compose.waitForIdle()
        assertEquals(listOf("rename:Brot und Butter"), calls)
        title.performTextClearance()
        title.performImeAction()
        compose.waitForIdle()
        assertEquals(listOf("rename:Brot und Butter"), calls)
        compose.onNodeWithText(bread.title).assertExists()
    }

    @Test
    fun anEncryptedRowReadsItsWordsWithTheKey() {
        val encryptedPage = TodoPage(page.todos + secret.copy(id = "s1", number = 20), loaded = true)
        showPage(state = TodosState(me = me, keyOnPhone = true, opened = opened(secret)), page = encryptedPage)
        compose.onNodeWithText("Call the dentist", substring = true).assertExists()
    }
}
