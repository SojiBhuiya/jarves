package com.sojibhuiya.jarves.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.sojibhuiya.jarves.chat.ProjectRepository
import com.sojibhuiya.jarves.chat.ProjectStorage
import kotlinx.coroutines.flow.first

/**
 * Project storage on top of the app's existing DataStore file.
 *
 * Projects use their own preference key, so provider records, ciphertext, the assistant name
 * and the conversations are neither read nor rewritten by the projects feature.
 */
class DataStoreProjectStorage(private val context: Context) : ProjectStorage {

    override suspend fun read(): String? =
        context.jarvesDataStore.data.first()[PrefKeys.PROJECTS_JSON]

    override suspend fun write(value: String) {
        context.jarvesDataStore.edit { it[PrefKeys.PROJECTS_JSON] = value }
    }
}

object ProjectModule {
    fun repository(context: Context): ProjectRepository =
        ProjectRepository(DataStoreProjectStorage(context))
}
