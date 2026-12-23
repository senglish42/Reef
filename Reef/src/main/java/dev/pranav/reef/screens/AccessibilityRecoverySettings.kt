package dev.pranav.reef.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.pranav.reef.R
import dev.pranav.reef.util.AccessibilityRecovery
import dev.pranav.reef.util.ServiceHealthChecker
import dev.pranav.reef.util.prefs

@Composable
fun AccessibilityRecoverySettings() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasWritePermission by remember {
        mutableStateOf(AccessibilityRecovery.hasWriteSecureSettingsPermission(context))
    }
    var serviceEnabled by remember {
        mutableStateOf(ServiceHealthChecker.isAccessibilitySettingEnabled(context))
    }
    var recoveryEnabled by remember {
        mutableStateOf(prefs.getBoolean(AccessibilityRecovery.PREF_KEY, false))
    }

    DisposableEffect(lifecycleOwner) {
        fun refreshState() {
            hasWritePermission =
                AccessibilityRecovery.hasWriteSecureSettingsPermission(context)
            serviceEnabled = ServiceHealthChecker.isAccessibilitySettingEnabled(context)
            recoveryEnabled = prefs.getBoolean(AccessibilityRecovery.PREF_KEY, false)
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshState()
        }
        refreshState()
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val copyToast = stringResource(R.string.accessibility_recovery_copied)
    val command = ".\\adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    SettingsCard(index = 0, listSize = 1) {
        Column {
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.accessibility_recovery_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(R.string.accessibility_recovery_description),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                trailingContent = {
                    Switch(
                        checked = recoveryEnabled,
                        enabled = hasWritePermission && serviceEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && (!hasWritePermission || !serviceEnabled)) {
                                return@Switch
                            }
                            prefs.edit {
                                putBoolean(AccessibilityRecovery.PREF_KEY, enabled)
                            }
                            recoveryEnabled = enabled
                        }
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )

            if (!hasWritePermission) {
                Text(
                    text = stringResource(R.string.accessibility_recovery_permission_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                )
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                            as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText("ADB command", command)
                        )
                        Toast.makeText(context, copyToast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                ) {
                    Text(stringResource(R.string.accessibility_recovery_copy_command))
                }
            } else if (!serviceEnabled) {
                TextButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                ) {
                    Text(stringResource(R.string.accessibility_recovery_enable_first))
                }
            }
        }
    }
}
