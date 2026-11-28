package com.idonotknowu.callblocker

import android.Manifest
import android.content.pm.PackageManager
import android.telecom.Call
import android.telecom.CallScreeningService
import com.idonotknowu.callblocker.data.AppDatabase
import com.idonotknowu.callblocker.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

class CallBlockerService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }

        val enabled = Prefs.isEnabled(this)
        val canReadContacts =
            checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!enabled || !canReadContacts) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }

        val number = details.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() }
        val repeatBypassEnabled = Prefs.isRepeatBypassEnabled(this)
        val db = AppDatabase.get(applicationContext)
        val screener = CallScreener(
            blockedCallDao = db.blockedCallDao(),
            temporaryAllowedDao = db.temporaryAllowedDao(),
            mutex = screeningMutex,
        )

        scope.launch {
            val shouldBlock = runCatching {
                screener.screen(
                    enabled = enabled,
                    canReadContacts = canReadContacts,
                    repeatBypassEnabled = repeatBypassEnabled,
                    number = number,
                    isInContacts = { ContactChecker.isInContacts(this@CallBlockerService, it) },
                )
            }.getOrElse { false }

            val response = if (shouldBlock) {
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipNotification(true)
                    .setSkipCallLog(true)
                    .build()
            } else {
                CallResponse.Builder().build()
            }
            respondToCall(details, response)
        }
    }

    companion object {
        private val screeningMutex = Mutex()
    }
}
