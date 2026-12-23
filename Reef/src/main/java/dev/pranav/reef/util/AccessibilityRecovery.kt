package dev.pranav.reef.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.pranav.reef.accessibility.BlockerService
import java.util.concurrent.TimeUnit

/**
 * Opt-in recovery helper for devices that clear the installed TideFocus service
 * from the enabled accessibility list during boot. In the recovery-test build this
 * restores the stable package, preserving its existing app data and blocklist.
 * This uses development-only WRITE_SECURE_SETTINGS, granted explicitly with ADB.
 */
object AccessibilityRecovery {
    const val PREF_KEY = "accessibility_recovery_enabled"
    private const val TAG = "AccessibilityRecovery"
    private const val WORK_NAME = "TideFocusAccessibilityRecovery"
    // The debug recovery helper targets the already-installed stable TideFocus app.
    private const val TARGET_APPLICATION_ID = "com.senglish42.tidefocus"

    fun hasWriteSecureSettingsPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    private fun targetComponent(): ComponentName = ComponentName(
        TARGET_APPLICATION_ID,
        BlockerService::class.java.name
    )

    fun isTargetServiceInstalled(context: Context): Boolean = try {
        context.packageManager.getServiceInfo(targetComponent(), 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun isServiceListedAsEnabled(context: Context): Boolean {
        val expected = targetComponent().flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()

        return enabled.split(':').any { it.trim().equals(expected, ignoreCase = true) }
    }

    fun isTargetServiceEnabled(context: Context): Boolean =
        Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        ) == 1 && isServiceListedAsEnabled(context)

    fun scheduleAfterBoot(context: Context) {
        val safeContext = context.createDeviceProtectedStorageContext()
        val prefs = safeContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

        if (!prefs.getBoolean(PREF_KEY, false)) {
            Log.i(TAG, "Recovery is not armed; skipping boot recovery")
            return
        }

        if (!hasWriteSecureSettingsPermission(context)) {
            Log.w(TAG, "WRITE_SECURE_SETTINGS was not granted; cannot recover accessibility")
            return
        }

        // ColorOS cleared the setting shortly after boot in the captured logs.
        // Delay the write so it runs after the observed system cleanup.
        val request = OneTimeWorkRequestBuilder<AccessibilityRecoveryWorker>()
            .setInitialDelay(2, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 2, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
        Log.i(TAG, "Scheduled accessibility recovery after boot")
    }

    internal fun restore(context: Context): Boolean {
        val safeContext = context.createDeviceProtectedStorageContext()
        val prefs = safeContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

        if (!prefs.getBoolean(PREF_KEY, false)) {
            Log.i(TAG, "Recovery was disabled before the worker ran")
            return true
        }

        if (!hasWriteSecureSettingsPermission(context)) {
            Log.e(TAG, "WRITE_SECURE_SETTINGS permission is missing")
            return false
        }

        if (!isTargetServiceInstalled(context)) {
            Log.e(TAG, "The installed TideFocus accessibility service was not found")
            return false
        }

        val component = targetComponent().flattenToString()
        val currentValue = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()

        val services = currentValue.split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()

        if (services.none { it.equals(component, ignoreCase = true) }) {
            services.add(component)
        }

        // Preserve every other enabled accessibility service.
        val serviceListWritten = Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            services.joinToString(":")
        )

        // The system-wide switch must be on for Android to bind enabled services.
        val accessibilityEnabledWritten = Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            1
        )

        val success = serviceListWritten &&
            accessibilityEnabledWritten &&
            isServiceListedAsEnabled(context) &&
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            ) == 1

        Log.i(TAG, "Accessibility restore result: $success")
        return success
    }
}

class AccessibilityRecoveryWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {
    override fun doWork(): Result {
        return if (AccessibilityRecovery.restore(applicationContext)) {
            Result.success()
        } else if (runAttemptCount < 3) {
            Log.w("AccessibilityRecovery", "Restore attempt failed; scheduling a retry")
            Result.retry()
        } else {
            Log.e("AccessibilityRecovery", "Restore failed after $runAttemptCount attempts")
            Result.failure()
        }
    }
}
