package com.idonotknowu.callblocker

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.idonotknowu.callblocker.ui.AppTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.idonotknowu.callblocker.data.AppDatabase
import com.idonotknowu.callblocker.data.Prefs
import com.idonotknowu.callblocker.ui.BlockedListScreen
import com.idonotknowu.callblocker.ui.HomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.get(this)
        val dao = db.blockedCallDao()
        val tempAllowedDao = db.temporaryAllowedDao()

        enableEdgeToEdge()
        setContent {
            AppTheme {
              Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.systemBarsPadding()) {
                var showList by remember { mutableStateOf(false) }
                var active by remember { mutableStateOf(isActive(this)) }
                var repeatBypassEnabled by remember { mutableStateOf(Prefs.isRepeatBypassEnabled(this)) }
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                val calls by dao.observeAll().collectAsState(initial = emptyList())
                val allTemporaryAllowed by tempAllowedDao.observeAll().collectAsState(initial = emptyList())
                val activeTemporaryAllowed = allTemporaryAllowed.filter { it.expiresAt > now }
                val coroutineScope = rememberCoroutineScope()

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    active = isActive(this)
                    now = System.currentTimeMillis()
                }

                val roleLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) {
                    Prefs.setEnabled(this, hasRole(this))
                    active = isActive(this)
                }
                val requestRole = {
                    if (hasRole(this)) {
                        Prefs.setEnabled(this, true)
                        active = true
                    } else {
                        val rm = getSystemService(RoleManager::class.java)
                        roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                    }
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted -> if (granted) requestRole() }

                if (showList) {
                    BlockedListScreen(
                        calls = calls,
                        onBack = { showList = false },
                        temporaryAllowed = activeTemporaryAllowed,
                        onRevokeTemporaryAllowed = { normalized ->
                            val revokeAt = System.currentTimeMillis()
                            now = revokeAt
                            coroutineScope.launch(Dispatchers.IO) {
                                tempAllowedDao.revoke(normalized, revokeAt)
                            }
                        },
                    )
                } else {
                    HomeScreen(
                        active = active,
                        blockedCount = calls.size,
                        onToggle = {
                            if (active) {
                                Prefs.setEnabled(this, false)
                                active = false
                            } else if (hasContactsPermission(this)) {
                                requestRole()
                            } else {
                                permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        onShowBlocked = {
                            now = System.currentTimeMillis()
                            showList = true
                        },
                        repeatBypassEnabled = repeatBypassEnabled,
                        onToggleRepeatBypass = { enabled ->
                            Prefs.setRepeatBypassEnabled(this, enabled)
                            repeatBypassEnabled = enabled
                        },
                    )
                }
              }
            }
        }
    }

    private fun hasRole(context: Context) =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)

    private fun hasContactsPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    private fun isActive(context: Context) = Prefs.isEnabled(context) && hasRole(context)
}
