package com.example.roomnativefuzzysearch.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.example.roomnativefuzzysearch.WordEntry

/**
 * Single-screen dictionary UI backed by Paging 3 [LazyPagingItems].
 *
 * Bounds-checks [LazyPagingItems.peek] and indexing inside lambdas so rapid query changes
 * that shrink the Paging snapshot mid-scroll cannot trigger `IndexOutOfBoundsException`.
 */
@Composable
fun DictionaryScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    words: LazyPagingItems<WordEntry>,
    modifier: Modifier = Modifier
) {
    DictionaryScreenContent(
        query = query,
        onQueryChange = onQueryChange,
        itemCount = { words.itemCount },
        itemKey = { index ->
            if (index in 0 until words.itemCount) words.peek(index)?.id ?: index else index
        },
        itemAt = { index -> if (index in 0 until words.itemCount) words[index] else null },
        isRefreshing = words.loadState.refresh is LoadState.Loading,
        isAppending = words.loadState.append is LoadState.Loading,
        refreshError = (words.loadState.refresh as? LoadState.Error)?.error,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DictionaryScreenContent(
    query: String,
    onQueryChange: (String) -> Unit,
    itemCount: () -> Int,
    itemKey: (Int) -> Any,
    itemAt: (Int) -> WordEntry?,
    isRefreshing: Boolean,
    isAppending: Boolean,
    refreshError: Throwable?,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var selectedEntry by remember { mutableStateOf<WordEntry?>(null) }
    val listState = rememberLazyListState()
    val count = itemCount()

    LaunchedEffect(query.trim()) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Dictionary",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(14.dp))
            SearchField(
                value = query,
                onValueChange = onQueryChange
            )
        }

        if (isRefreshing && count > 0) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.background
            )
        } else {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isRefreshing && count == 0 -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp)
                    }
                }

                refreshError != null && count == 0 -> {
                    EmptyDictionaryState(
                        title = "Unable to load dictionary",
                        subtitle = refreshError.localizedMessage ?: "Please restart the app and try again."
                    )
                }

                !isRefreshing && count == 0 -> {
                    EmptyDictionaryState(
                        title = "No definitions found",
                        subtitle = "Check the spelling or try searching for a related word."
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxSize()
                            .testTag("word_list"),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        // Read `itemCount()` directly inside `LazyListScope` so Compose observes
                        // Paging snapshot updates synchronously during layout/measure.
                        items(
                            count = itemCount(),
                            key = itemKey
                        ) { index ->
                            val entry = itemAt(index) ?: return@items
                            WordRow(
                                entry = entry,
                                onClick = {
                                    focusManager.clearFocus()
                                    selectedEntry = entry
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 20.dp),
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }

                        if (isAppending) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        ModalBottomSheet(
            onDismissRequest = { selectedEntry = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            WordDetailContent(entry = entry)
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit
) {
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .widthIn(max = 488.dp)
            .fillMaxWidth()
            .testTag("search_field"),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = {
            Text(
                text = "Search words…",
                style = MaterialTheme.typography.bodyLarge
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search"
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.testTag("clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear search"
                    )
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        )
    )
}

@Composable
private fun WordRow(
    entry: WordEntry,
    onClick: () -> Unit
) {
    val partOfSpeech = remember(entry.wordtype) { formatPartOfSpeech(entry.wordtype) }
    val previewDefinition = remember(entry.definition) {
        entry.definition
            .substringBefore(" • ")
            .replaceFirst(Regex("^\\d+\\.\\s*"), "")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .testTag("word_row")
            .padding(horizontal = 20.dp, vertical = 15.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = entry.word,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (partOfSpeech.isNotEmpty()) {
                Text(
                    text = partOfSpeech,
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = previewDefinition,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun WordDetailContent(entry: WordEntry) {
    val context = LocalContext.current
    var copied by remember(entry.id) { mutableStateOf(false) }
    val partOfSpeech = remember(entry.wordtype) { formatPartOfSpeech(entry.wordtype) }
    val senses = remember(entry.definition) { parseSenses(entry.definition) }

    // Absorbs leftover upward scroll/fling deltas (`y < 0`) so an already-expanded ModalBottomSheet
    // does not forward negative velocity into `SheetState.settle()`, while preserving downward
    // swipe-to-dismiss (`y > 0`).
    val consumeUpwardOverscroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(consumeUpwardOverscroll)
            .verticalScroll(rememberScrollState())
            .testTag("detail_sheet")
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = entry.word,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                modifier = Modifier.testTag("copy_button"),
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(entry.word, "${entry.word} — ${entry.definition}")
                    )
                    copied = true
                }
            ) {
                Text(if (copied) "Copied" else "Copy")
            }
        }

        if (partOfSpeech.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = partOfSpeech,
                    style = MaterialTheme.typography.labelMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))

        senses.forEachIndexed { index, sense ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (senses.size > 1) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(26.dp)
                    )
                }
                Text(
                    text = sense,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EmptyDictionaryState(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Expands abbreviated lexicographical part-of-speech tags (e.g. `n.`, `v. t.`, `a.`) for display. */
internal fun formatPartOfSpeech(raw: String): String {
    val normalized = raw.trim().lowercase()
    return when (normalized) {
        "n." -> "noun"
        "n. pl.", "pl." -> "plural noun"
        "v." -> "verb"
        "v. t." -> "transitive verb"
        "v. i." -> "intransitive verb"
        "v. t. & i." -> "verb"
        "a." -> "adjective"
        "adv." -> "adverb"
        "prep." -> "preposition"
        "pron." -> "pronoun"
        "conj." -> "conjunction"
        "interj." -> "interjection"
        "imp. & p. p.", "p. p." -> "past participle"
        "p. pr. & vb. n." -> "participle"
        else -> raw.trim()
    }
}

/** Splits bullet-delimited dictionary definitions (`•`) into clean individual senses. */
internal fun parseSenses(definition: String): List<String> =
    definition
        .split(" • ")
        .map { it.replaceFirst(Regex("^\\d+\\.\\s*"), "").trim() }
        .filter { it.isNotEmpty() }

private val SamplePreviewWords = listOf(
    WordEntry(
        id = 1L,
        word = "dictionary",
        wordtype = "n.",
        definition = "A book containing the words of a language, arranged alphabetically, with explanations of their meanings; a lexicon; a vocabulary."
    ),
    WordEntry(
        id = 2L,
        word = "diction",
        wordtype = "n.",
        definition = "Choice of words for the expression of ideas; the construction, disposition, and application of words in discourse, with regard to clearness, accuracy, variety, etc."
    ),
    WordEntry(
        id = 3L,
        word = "dictum",
        wordtype = "n.",
        definition = "An authoritative statement; a dogmatic saying; an apothegm. • An extrajudicial opinion expressed by a judge."
    ),
    WordEntry(
        id = 4L,
        word = "didactic",
        wordtype = "a.",
        definition = "Fitted or intended to teach; conveying instruction; preceptive; instructive, as a didactic poem."
    ),
    WordEntry(
        id = 5L,
        word = "ephemeral",
        wordtype = "a.",
        definition = "Beginning and ending in a day; existing only, or no longer than, a day; short-lived; fleeting."
    ),
    WordEntry(
        id = 6L,
        word = "lucid",
        wordtype = "a.",
        definition = "Shining; bright; resplendent. • Clear; transparent; pellucid, as a lucid stream. • Presenting a clear view; easily understood; distinct."
    )
)

@Preview(name = "Dictionary (Light)", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun DictionaryScreenLightPreview() {
    DictionaryTheme(darkTheme = false) {
        DictionaryScreenContent(
            query = "dictonary",
            onQueryChange = {},
            itemCount = { SamplePreviewWords.size },
            itemKey = { SamplePreviewWords[it].id },
            itemAt = { SamplePreviewWords[it] },
            isRefreshing = false,
            isAppending = false,
            refreshError = null
        )
    }
}

@Preview(name = "Dictionary (Dark)", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun DictionaryScreenDarkPreview() {
    DictionaryTheme(darkTheme = true) {
        DictionaryScreenContent(
            query = "",
            onQueryChange = {},
            itemCount = { SamplePreviewWords.size },
            itemKey = { SamplePreviewWords[it].id },
            itemAt = { SamplePreviewWords[it] },
            isRefreshing = false,
            isAppending = false,
            refreshError = null
        )
    }
}

@Preview(name = "Word Detail Sheet")
@Composable
private fun WordDetailPreview() {
    DictionaryTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            WordDetailContent(entry = SamplePreviewWords.last())
        }
    }
}
