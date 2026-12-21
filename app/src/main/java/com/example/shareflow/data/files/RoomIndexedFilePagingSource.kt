package com.example.shareflow.data.files

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSortSpec
import com.example.shareflow.domain.model.LocalFileEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * SQL-backed Jetpack Paging 3 [PagingSource] backed by [IndexedFileDao] `LIMIT`/`OFFSET` queries.
 * Keeps UI responsiveness smooth and memory footprint O(pageSize) regardless of total storage size.
 */
class RoomIndexedFilePagingSource(
    private val indexedFileDao: IndexedFileDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val category: FileCategory?,
    private val searchQuery: String,
    private val sortSpec: FileSortSpec,
    private val sourceType: String? = null
) : PagingSource<Int, LocalFileEntry>() {

    override fun getRefreshKey(state: PagingState<Int, LocalFileEntry>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor)
        return page?.prevKey?.plus(state.config.pageSize)
            ?: page?.nextKey?.minus(state.config.pageSize)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LocalFileEntry> {
        return try {
            val offset = (params.key ?: 0).coerceAtLeast(0)
            val limit = params.loadSize.coerceAtLeast(1)

            val (rows, totalCount) = withContext(ioDispatcher) {
                val query = IndexedFileDao.buildPagedQuery(
                    category = category,
                    searchQuery = searchQuery,
                    sortSpec = sortSpec,
                    limit = limit,
                    offset = offset,
                    sourceType = sourceType
                )
                val countQuery = IndexedFileDao.buildCountQuery(
                    category = category,
                    searchQuery = searchQuery,
                    sourceType = sourceType
                )
                val entities = indexedFileDao.queryPagedRaw(query)
                val total = indexedFileDao.countMatchingRaw(countQuery)
                entities.map { it.toDomainModel() } to total
            }

            val prevKey = if (offset == 0) null else (offset - limit).coerceAtLeast(0)
            val nextKey = if (offset + rows.size < totalCount && rows.isNotEmpty()) {
                offset + rows.size
            } else {
                null
            }

            LoadResult.Page(
                data = rows,
                prevKey = prevKey,
                nextKey = nextKey
            )
        } catch (t: Throwable) {
            LoadResult.Error(t)
        }
    }
}
