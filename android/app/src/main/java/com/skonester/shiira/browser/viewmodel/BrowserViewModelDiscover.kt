package com.skonester.shiira.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.data.DiscoverCategory
import com.skonester.shiira.browser.data.DiscoverFeedRepository
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Hydrates Discover from today's disk cache without making any network requests.
 */
fun BrowserViewModel.hydrateDiscoverCacheIfPresent() {
    if (discoverJob?.isActive == true) return
    val current = _discoverState.value
    if (current.articles.isNotEmpty()) return

    viewModelScope.launch {
        val (cached, fetchedAt) = discoverRepository.getCachedArticles(current.selectedCategory)
        if (cached.isNotEmpty()) {
            _discoverState.update { state ->
                if (state.articles.isEmpty()) {
                    state.copy(
                        articles = cached,
                        lastUpdatedMs = fetchedAt,
                        errorMessage = null
                    )
                } else {
                    state
                }
            }
        }
    }
}

/**
 * Triggered ONLY when the Discover section actually becomes visible on the Home screen.
 * Enforces the 24-hour daily cache TTL so users who don't scroll down—or already fetched today—
 * never trigger redundant network reloads.
 */
fun BrowserViewModel.onDiscoverVisible() {
    val state = _discoverState.value
    val now = System.currentTimeMillis()
    val isCacheFresh = state.articles.isNotEmpty() &&
        state.lastUpdatedMs > 0L &&
        (now - state.lastUpdatedMs) < DiscoverFeedRepository.DAILY_CACHE_TTL_MS

    if (isCacheFresh || state.isLoading || state.isRefreshingMore || discoverJob?.isActive == true) {
        return
    }

    discoverJob = viewModelScope.launch {
        val (cached, fetchedAt) = discoverRepository.getCachedArticles(state.selectedCategory)
        val diskFresh = cached.isNotEmpty() &&
            fetchedAt > 0L &&
            (System.currentTimeMillis() - fetchedAt) < DiscoverFeedRepository.DAILY_CACHE_TTL_MS

        if (diskFresh) {
            _discoverState.update {
                it.copy(
                    articles = cached,
                    lastUpdatedMs = fetchedAt,
                    isLoading = false,
                    errorMessage = null
                )
            }
            return@launch
        }

        _discoverState.update {
            it.copy(
                articles = if (it.articles.isEmpty()) cached else it.articles,
                lastUpdatedMs = if (it.lastUpdatedMs == 0L) fetchedAt else it.lastUpdatedMs,
                isLoading = cached.isEmpty(),
                errorMessage = null
            )
        }

        val result = discoverRepository.loadFeed(state.selectedCategory, forceRefresh = false)
        result.fold(
            onSuccess = { (items, updatedAt) ->
                _discoverState.update {
                    it.copy(
                        articles = items,
                        lastUpdatedMs = updatedAt,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            },
            onFailure = { err ->
                _discoverState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (it.articles.isEmpty()) {
                            err.message ?: "Unable to load daily stories"
                        } else {
                            null
                        }
                    )
                }
            }
        )
    }
}

/**
 * Explicitly triggered by "Pull More to refresh" at the bottom of Discover (or header refresh).
 * Loads fresh news stories, updates the daily cache, and increments [refreshScrollNonce] so the
 * Home screen smoothly scrolls back up ONLY to the Discover section start header.
 */
fun BrowserViewModel.refreshDiscoverMore(scrollBackToHeader: Boolean = true) {
    val category = _discoverState.value.selectedCategory
    discoverJob?.cancel()
    discoverJob = viewModelScope.launch {
        _discoverState.update {
            it.copy(
                isRefreshingMore = true,
                errorMessage = null
            )
        }
        val result = discoverRepository.loadFeed(category, forceRefresh = true)
        result.fold(
            onSuccess = { (items, updatedAt) ->
                _discoverState.update {
                    it.copy(
                        articles = items,
                        lastUpdatedMs = updatedAt,
                        isLoading = false,
                        isRefreshingMore = false,
                        errorMessage = null,
                        refreshScrollNonce = if (scrollBackToHeader) {
                            it.refreshScrollNonce + 1
                        } else {
                            it.refreshScrollNonce
                        }
                    )
                }
            },
            onFailure = { err ->
                _discoverState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshingMore = false,
                        errorMessage = if (it.articles.isEmpty()) {
                            err.message ?: "Unable to refresh daily stories"
                        } else {
                            null
                        }
                    )
                }
                if (_discoverState.value.articles.isNotEmpty()) {
                    showSnackbar("Couldn't reach news feed right now")
                }
            }
        )
    }
}
