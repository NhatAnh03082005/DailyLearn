package com.example.dailylearn.feature.account.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/** Keeps one [ViewModelStore] for the active session and clears it when the user or workspace changes. */
internal class SessionViewModelStores : ViewModel() {
    private var currentKey: String? = null
    private var currentStore: ViewModelStore? = null

    fun storeFor(key: String): ViewModelStore {
        val existing = currentStore
        if (existing != null && currentKey == key) return existing
        existing?.clear()
        return ViewModelStore().also {
            currentKey = key
            currentStore = it
        }
    }

    /** Drops the previous account's ViewModels, for example after signing out. */
    fun clear() {
        currentStore?.clear()
        currentStore = null
        currentKey = null
    }

    override fun onCleared() = clear()
}

/**
 * Gives [content] ViewModels and navigation state that belong to one user and workspace only. Screens built for
 * a single `StudySession` therefore never show data from the previous account or workspace (F03 isolation).
 */
@Composable
internal fun SessionScope(userId: String, workspaceId: String, content: @Composable () -> Unit) {
    val stores = viewModel<SessionViewModelStores>()
    val key = "$userId/$workspaceId"
    val owner = remember(key) {
        val store = stores.storeFor(key)
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        key(key) { content() }
    }
}
