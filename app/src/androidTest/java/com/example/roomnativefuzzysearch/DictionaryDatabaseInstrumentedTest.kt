package com.example.roomnativefuzzysearch

import androidx.lifecycle.ViewModelProvider
import androidx.paging.PagingSource
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.swipeUp
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests verifying the bundled 111k-word SQLite asset, `libLavenshtein.so` native
 * extension loading via `BundledSQLiteDriver`, and Paging 3 scroll-then-search stability.
 */
@RunWith(AndroidJUnit4::class)
class DictionaryDatabaseInstrumentedTest {

    private lateinit var database: MyDatabase

    @Before
    fun setUp() {
        database = provideMyDatabase(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getAllWords_loadsFirstPageFromBundledDictionary() = runTest {
        val pagingSource = database.wordDao().getAllWords()
        val result = pagingSource.load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = 30,
                placeholdersEnabled = false
            )
        )
        assertTrue(result is PagingSource.LoadResult.Page)
        val page = result as PagingSource.LoadResult.Page
        assertTrue(page.data.size == 30)
    }

    @Test
    fun searchWords_resolvesTyposViaNativeLevenshtein() = runTest {
        val pagingSource = database.wordDao().searchWords(buildFuzzySearchQuery("dictonary"))
        val result = pagingSource.load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = 20,
                placeholdersEnabled = false
            )
        )
        assertTrue(result is PagingSource.LoadResult.Page)
        val words = (result as PagingSource.LoadResult.Page).data.map { it.word }
        assertTrue("Expected 'dictionary' in fuzzy results: $words", "dictionary" in words)
    }

    @Test
    fun scrollingPastInitialPageThenSearching_doesNotCrash() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Thread.sleep(700)
            repeat(8) {
                onView(isRoot()).perform(swipeUp())
                Thread.sleep(200)
            }

            for (query in listOf("dictonary", "zzzzzzzzzz", "")) {
                scenario.onActivity { activity ->
                    val vm = ViewModelProvider(activity)[DictionaryViewModel::class.java]
                    vm.onSearchQueryChange(query)
                }
                Thread.sleep(600)
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            }
        }
    }
}
