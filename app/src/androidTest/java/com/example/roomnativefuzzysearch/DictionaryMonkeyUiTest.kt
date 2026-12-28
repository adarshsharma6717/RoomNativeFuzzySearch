package com.example.roomnativefuzzysearch

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import androidx.test.espresso.IdlingPolicies
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Stress & monkey UI test suite exercising rapid search mutations, deep Paging flings,
 * adversarial/SQL-injection/5KB paste inputs, bottom-sheet gesture edge cases, and Activity recreation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DictionaryMonkeyUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>(
        effectContext = UnconfinedTestDispatcher()
    )

    private val monkeyQueries = listOf(
        "",
        "a",
        "ab",
        "dic",
        "dict",
        "dictonary",
        "andriod",
        "ephemral",
        "recieve",
        "lucid",
        "zzzzqxjkv999",
        "   ",
        "%",
        "_",
        "\\",
        "%_\\_",
        "'; DROP TABLE entries; --",
        "café",
        "naïve",
        "🔍📚✨",
        "مرحبا",
        "日本語",
        "supercalifragilisticexpialidocious".repeat(5)
    )

    @Before
    fun configureIdlingTimeout() {
        IdlingPolicies.setIdlingResourceTimeout(15, TimeUnit.SECONDS)
    }

    @Test
    fun swipingUpAndDownInsideDetailBottomSheet_doesNotHangOrCrash() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }

        // Regression test: upward fling on an already-expanded ModalBottomSheet with a short
        // verticalScroll child previously fed negative velocity into SheetState.settle(),
        // causing an infinite recomposition / ComposeNotIdleException.
        composeRule.onAllNodesWithTag("word_row")[0].performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isNotEmpty()
        }

        repeat(3) {
            composeRule.onNodeWithTag("detail_sheet").performTouchInput {
                swipeUp(durationMillis = 80)
            }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("detail_sheet").assertIsDisplayed()

        // Downward swipe should still dismiss the sheet smoothly
        composeRule.onNodeWithTag("detail_sheet").performTouchInput {
            swipeDown(durationMillis = 120)
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun seededMonkeyStressTest_survives200RapidRandomUiActions() {
        val rng = Random(20261228L)

        // Wait for initial dictionary page to populate
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }

        repeat(200) { step ->
            val sheetOpen =
                composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isNotEmpty()

            if (sheetOpen && rng.nextInt(100) < 65) {
                when (rng.nextInt(3)) {
                    0 -> {
                        val copyNodes =
                            composeRule.onAllNodesWithTag("copy_button").fetchSemanticsNodes()
                        if (copyNodes.isNotEmpty()) {
                            runCatching { composeRule.onNodeWithTag("copy_button").performClick() }
                        }
                    }

                    1 -> {
                        runCatching {
                            composeRule.onNodeWithTag("detail_sheet").performTouchInput {
                                if (rng.nextBoolean()) swipeUp(durationMillis = 80)
                                else swipeDown(durationMillis = 120)
                            }
                        }
                    }

                    else -> {
                        runCatching { Espresso.pressBack() }
                    }
                }
            } else if (!sheetOpen) {
                when (rng.nextInt(100)) {
                    in 0..34 -> {
                        val listNodes =
                            composeRule.onAllNodesWithTag("word_list").fetchSemanticsNodes()
                        val goUp = rng.nextBoolean()
                        val duration = rng.nextLong(45L, 160L)
                        if (listNodes.isNotEmpty()) {
                            runCatching {
                                composeRule.onNodeWithTag("word_list").performTouchInput {
                                    if (goUp) swipeUp(durationMillis = duration)
                                    else swipeDown(durationMillis = duration)
                                }
                            }
                        }
                    }

                    in 35..74 -> {
                        val nextQuery = monkeyQueries[rng.nextInt(monkeyQueries.size)]
                        runCatching {
                            composeRule.onNodeWithTag("search_field")
                                .performTextReplacement(nextQuery)
                        }
                    }

                    in 75..84 -> {
                        val clearNodes =
                            composeRule.onAllNodesWithTag("clear_button").fetchSemanticsNodes()
                        if (clearNodes.isNotEmpty()) {
                            runCatching { composeRule.onNodeWithTag("clear_button").performClick() }
                        }
                    }

                    in 85..91 -> {
                        runCatching { composeRule.onNodeWithTag("search_field").performImeAction() }
                    }

                    else -> {
                        val rows = composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes()
                        if (rows.isNotEmpty()) {
                            val picked = rng.nextInt(rows.size)
                            runCatching {
                                composeRule.onAllNodesWithTag("word_row")[picked].performClick()
                            }
                        }
                    }
                }
            } else {
                runCatching { Espresso.pressBack() }
            }

            // Tiny jitter so events collide mid-debounce (220ms) and mid-paging load
            if (step % 4 == 0) {
                Thread.sleep(rng.nextLong(10L, 60L))
            }
        }

        // Clean up any open bottom sheet and verify the app still resolves searches accurately
        repeat(2) {
            if (composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isNotEmpty()) {
                Espresso.pressBack()
                composeRule.waitForIdle()
            }
        }
        composeRule.onNodeWithTag("search_field").performTextReplacement("dictonary")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTextSafe("dictionary")
        }
        composeRule.onNodeWithText("dictionary").assertIsDisplayed()
    }

    @Test
    fun rapidScrollAndQueryThrashing_acrossLengthBoundaries() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }

        // Fling deep into the 111k-word list so Paging loads multiple pages
        repeat(10) {
            composeRule.onNodeWithTag("word_list").performTouchInput {
                swipeUp(durationMillis = 60)
            }
        }

        // Rapidly cross 0 -> 1 -> 2 -> 3 -> 4+ -> 0 length thresholds mid-scroll
        val thrashSequence = listOf(
            "a", "ab", "abc", "abcd", "", "zzzzzzzzzz", "d", "di", "dic",
            "dictonary", "", "ep", "eph", "ephemral", "   ", "%", "lucid", ""
        )
        thrashSequence.forEachIndexed { index, q ->
            composeRule.onNodeWithTag("search_field").performTextReplacement(q)
            if (index % 3 == 0) {
                val listNodes = composeRule.onAllNodesWithTag("word_list").fetchSemanticsNodes()
                if (listNodes.isNotEmpty()) {
                    runCatching {
                        composeRule.onNodeWithTag("word_list").performTouchInput {
                            swipeUp(durationMillis = 70)
                        }
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun extremePasteAndAdversarialInputs_stayResponsiveAndSafe() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }

        val adversarialInputs = listOf(
            "x".repeat(5_000),
            "dict\u0000ionary",
            "dict\nion\tary",
            "%%%%____\\\\\\\\",
            "' OR '1'='1",
            "\uD83D\uDD0D".repeat(200)
        )

        for (input in adversarialInputs) {
            val elapsedMs = measureTimeMillis {
                composeRule.onNodeWithTag("search_field").performTextReplacement(input)
                composeRule.waitForIdle()
                Thread.sleep(300)
                composeRule.waitForIdle()
            }
            assertTrue(
                "Adversarial input (len=${input.length}) took too long: ${elapsedMs}ms",
                elapsedMs < 4_000L
            )
        }

        // Ensure database & UI remain intact afterwards
        composeRule.onNodeWithTag("search_field").performTextClearance()
        composeRule.onNodeWithTag("search_field").performTextReplacement("lucid")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTextSafe("lucid")
        }
        composeRule.onNodeWithText("lucid").assertIsDisplayed()
    }

    @Test
    fun rapidBottomSheetAndActivityRecreation_doesNotCrash() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes().isNotEmpty()
        }

        // Open & close several word detail sheets rapidly, clicking Copy on each
        repeat(5) { idx ->
            val rows = composeRule.onAllNodesWithTag("word_row").fetchSemanticsNodes()
            if (rows.isNotEmpty()) {
                composeRule.onAllNodesWithTag("word_row")[idx % rows.size].performClick()
                composeRule.waitUntil(timeoutMillis = 3_000) {
                    composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithTag("copy_button").performClick()
                Espresso.pressBack()
                composeRule.waitUntil(timeoutMillis = 3_000) {
                    composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isEmpty()
                }
            }
        }

        // Search, open a detail sheet, and recreate Activity (simulating rotation / config change)
        composeRule.onNodeWithTag("search_field").performTextReplacement("dictonary")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTextSafe("dictionary")
        }
        composeRule.onAllNodesWithTag("word_row")[0].performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("detail_sheet").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        // Query in ViewModel should survive recreation and still display 'dictionary'
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTextSafe("dictionary")
        }
        composeRule.onNodeWithText("dictionary").assertIsDisplayed()
    }

    private fun AndroidComposeTestRule<*, *>.onAllNodesWithTextSafe(
        text: String
    ): Boolean = runCatching {
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }.getOrDefault(false)
}
