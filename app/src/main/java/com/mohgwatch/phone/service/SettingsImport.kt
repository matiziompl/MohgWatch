package com.mohgwatch.phone.service

import android.content.Context
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.CredentialStore
import com.mohgwatch.phone.data.SettingsExport
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.widget.WidgetUpdateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object SettingsImport {
    /** Stores imported settings, then refreshes the service, the watch and the widgets; [onSaved] runs in between. */
    suspend fun apply(context: Context, imported: UserSettings, onSaved: () -> Unit = {}) {
        val stored = withContext(Dispatchers.IO) { SettingsStore(context).update { SettingsExport.forImport(imported, it) } }
        onSaved()
        if (!stored.isSyncEnabled) {
            GlucoseSyncService.stop(context)
        } else if (withContext(Dispatchers.IO) { CredentialStore(context).isReady(stored.dataSource) }) {
            GlucoseSyncService.start(context)
        }
        withContext(Dispatchers.IO) {
            DataLayerSender(context).sendSettings(stored)
            WidgetUpdateHelper.updateAllWidgets(context)
        }
    }
}
