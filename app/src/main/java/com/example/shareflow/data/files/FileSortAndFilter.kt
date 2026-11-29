package com.example.shareflow.data.files

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSortField
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.SortDirection

/**
 * Pure filtering and sorting pipeline for file collections.
 * Deterministic and safe for large directories.
 */
object FileSortAndFilter {

    fun countMatches(
        entries: List<LocalFileEntry>,
        query: String = "",
        categoryFilter: FileCategory? = null
    ): Int {
        val trimmedQuery = query.trim()
        if (categoryFilter == null && trimmedQuery.isEmpty()) return entries.size
        var count = 0
        for (i in entries.indices) {
            val entry = entries[i]
            if (categoryFilter != null && !entry.isDirectory && !entry.matchesCategory(categoryFilter)) {
                continue
            }
            if (trimmedQuery.isNotEmpty() &&
                !entry.displayName.contains(trimmedQuery, ignoreCase = true) &&
                !entry.mimeType.contains(trimmedQuery, ignoreCase = true)
            ) {
                continue
            }
            count++
        }
        return count
    }

    fun apply(
        entries: List<LocalFileEntry>,
        query: String = "",
        categoryFilter: FileCategory? = null,
        sortSpec: FileSortSpec = FileSortSpec()
    ): List<LocalFileEntry> {
        val trimmedQuery = query.trim()
        val filtered = if (categoryFilter == null && trimmedQuery.isEmpty()) {
            ArrayList(entries)
        } else {
            val out = ArrayList<LocalFileEntry>(entries.size.coerceAtMost(256))
            for (i in entries.indices) {
                val entry = entries[i]
                if (categoryFilter != null && !entry.isDirectory && !entry.matchesCategory(categoryFilter)) {
                    continue
                }
                if (trimmedQuery.isNotEmpty() &&
                    !entry.displayName.contains(trimmedQuery, ignoreCase = true) &&
                    !entry.mimeType.contains(trimmedQuery, ignoreCase = true)
                ) {
                    continue
                }
                out.add(entry)
            }
            out
        }

        if (filtered.size <= 1) return filtered

        val baseComparator = when (sortSpec.field) {
            FileSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { entry: LocalFileEntry ->
                entry.displayName
            }
            FileSortField.DATE_MODIFIED -> compareBy<LocalFileEntry> { it.lastModifiedEpochMillis }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
            FileSortField.SIZE -> compareBy<LocalFileEntry> { it.sizeBytes }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
            FileSortField.TYPE -> compareBy<LocalFileEntry> { it.category.ordinal }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.mimeType }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
        }

        val directional = if (sortSpec.direction == SortDirection.DESCENDING) {
            baseComparator.reversed()
        } else {
            baseComparator
        }

        val finalComparator = if (sortSpec.foldersFirst) {
            compareByDescending<LocalFileEntry> { it.isDirectory }.then(directional)
        } else {
            directional
        }

        filtered.sortWith(finalComparator)
        return filtered
    }
}

/**
 * Jetpack Paging 3 [PagingSource] delivering fixed-size slices of a file collection
 * so directories with thousands of entries remain smooth and memory-bounded in Compose.
 */
class FileListPagingSource(
    private val loadAllEntries: suspend () -> List<LocalFileEntry>,
    private val query: String,
    private val categoryFilter: FileCategory?,
    private val sortSpec: FileSortSpec,
    private val preSorted: Boolean = false
) : PagingSource<Int, LocalFileEntry>() {

    @Volatile
    private var cachedSortedEntries: List<LocalFileEntry>? = null

    override fun getRefreshKey(state: PagingState<Int, LocalFileEntry>): Int? {
        val anchorPosition = state.anchorPosition ?: return null
        val anchorPage = state.closestPageToPosition(anchorPosition)
        return anchorPage?.prevKey?.plus(1) ?: anchorPage?.nextKey?.minus(1)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LocalFileEntry> {
        return try {
            val allSorted = cachedSortedEntries ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val loaded = loadAllEntries()
                if (preSorted) {
                    loaded
                } else {
                    FileSortAndFilter.apply(
                        entries = loaded,
                        query = query,
                        categoryFilter = categoryFilter,
                        sortSpec = sortSpec
                    )
                }
            }.also { cachedSortedEntries = it }

            val offset = (params.key ?: 0).coerceAtLeast(0)
            if (offset >= allSorted.size) {
                return LoadResult.Page(
                    data = emptyList(),
                    prevKey = if (offset == 0) null else (offset - params.loadSize).coerceAtLeast(0),
                    nextKey = null
                )
            }

            val endExclusive = (offset + params.loadSize).coerceAtMost(allSorted.size)
            val pageData = allSorted.subList(offset, endExclusive)
            val prevKey = if (offset == 0) null else (offset - params.loadSize).coerceAtLeast(0)
            val nextKey = if (endExclusive < allSorted.size) endExclusive else null

            LoadResult.Page(
                data = pageData,
                prevKey = prevKey,
                nextKey = nextKey
            )
        } catch (t: Throwable) {
            LoadResult.Error(t)
        }
    }
}
