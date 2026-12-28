package com.example.roomnativefuzzysearch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * Owns the user's search query and exposes a lifecycle-cached Paging 3 stream of [WordEntry] items.
 *
 * Non-empty queries are debounced by 220ms so rapid typing does not trigger redundant SQLite scans,
 * while clearing the search resets to the full alphabetical list immediately (0ms debounce).
 */
class DictionaryViewModel(private val wordDao: WordDao) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val pagedWords: Flow<PagingData<WordEntry>> = _searchQuery
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else 220L }
        .flatMapLatest { query ->
            Pager(
                config = PagingConfig(
                    pageSize = 30,
                    prefetchDistance = 15,
                    enablePlaceholders = false
                ),
                pagingSourceFactory = {
                    if (query.isEmpty()) {
                        wordDao.getAllWords()
                    } else {
                        wordDao.searchWords(buildFuzzySearchQuery(query))
                    }
                }
            ).flow
        }
        .cachedIn(viewModelScope)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    companion object {
        fun factory(wordDao: WordDao): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DictionaryViewModel(wordDao) as T
                }
            }
    }
}
