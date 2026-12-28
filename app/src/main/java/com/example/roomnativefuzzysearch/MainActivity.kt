package com.example.roomnativefuzzysearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.roomnativefuzzysearch.ui.DictionaryScreen
import com.example.roomnativefuzzysearch.ui.DictionaryTheme

/**
 * Single-activity entry point hosting the editorial Compose dictionary screen.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val wordDao = MyDatabase.getInstance(applicationContext).wordDao()

        setContent {
            DictionaryTheme {
                val viewModel: DictionaryViewModel = viewModel(
                    factory = DictionaryViewModel.factory(wordDao)
                )
                val query by viewModel.searchQuery.collectAsStateWithLifecycle()
                val words = viewModel.pagedWords.collectAsLazyPagingItems()

                DictionaryScreen(
                    query = query,
                    onQueryChange = viewModel::onSearchQueryChange,
                    words = words
                )
            }
        }
    }
}
