package br.com.cue.agentico.system

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.TextUtils
import br.com.cue.agentico.AgentAccessibilityService
import br.com.cue.agentico.BuildConfig
import br.com.cue.agentico.core.DiagnosticSummary

data class PermissionSnapshot(
    val overlayGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val cameraGranted: Boolean = false,
    val shizukuGranted: Boolean = false,
) {
    fun grantedPermissionIds(): Set<String> = buildSet {
        if (overlayGranted) add("system_alert_window")
        if (accessibilityEnabled) add("accessibility_service")
        if (cameraGranted) add("camera")
        if (shizukuGranted) add("shizuku")
    }

    fun requiredGrantedCount(): Int =
        (if (overlayGranted) 1 else 0) +
            (if (accessibilityEnabled) 1 else 0)

    fun grantedCount(): Int =
        requiredGrantedCount() +
            (if (cameraGranted) 1 else 0)
}

object SystemDiagnosticsReader {
    fun readPermissions(context: Context): PermissionSnapshot {
        val overlay = Settings.canDrawOverlays(context)
        val accessibility = isAccessibilityServiceEnabled(context)
        val camera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        val shizuku = runCatching { ShizukuBridge.refresh(context).isReady }.getOrDefault(false)
        return PermissionSnapshot(
            overlayGranted = overlay,
            accessibilityEnabled = accessibility,
            cameraGranted = camera,
            shizukuGranted = shizuku,
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, AgentAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component == expected) return true
        }
        return false
    }

    fun readSummary(context: Context): DiagnosticSummary {
        val perms = readPermissions(context)
        val battery = readBatteryStatus(context)
        val network = readNetworkStatus(context)
        val storage = readStorageBucket()
        val os = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        return DiagnosticSummary(
            batteryStatus = battery,
            networkStatus = network,
            storageFreeBucket = storage,
            osVersion = os,
            grantedPermissionsCount = perms.requiredGrantedCount(),
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    private fun readBatteryStatus(context: Context): String {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (pct >= 0) "$pct% · ${if (charging) "Carregando" else "Em uso"}" else "Indisponível"
        } catch (_: RuntimeException) {
            "Indisponível"
        }
    }

    private fun readNetworkStatus(context: Context): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Indisponível"
            val active = cm.activeNetwork ?: return "Desconectado"
            val caps = cm.getNetworkCapabilities(active) ?: return "Desconectado"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi ativo"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados móveis"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Conectado"
            }
        } catch (_: SecurityException) {
            "Sem acesso"
        }
    }

    private fun readStorageBucket(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            when {
                freeGb >= 20.0 -> "Amplo (> 20 GB livres)"
                freeGb >= 5.0 -> "Moderado (5–20 GB livres)"
                freeGb >= 1.0 -> "Baixo (1–5 GB livres)"
                else -> "Crítico (< 1 GB livre)"
            }
        } catch (_: RuntimeException) {
            "Indisponível"
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStart(context, intent, Intent(Settings.ACTION_SETTINGS))
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStart(context, intent, Intent(Settings.ACTION_SETTINGS))
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStart(context, intent, Intent(Settings.ACTION_SETTINGS))
    }

    fun openSystemSettings(context: Context) {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStart(context, intent, null)
    }

    fun buildShareableReport(
        diag: DiagnosticSummary,
        activeSkills: Int,
        totalSkills: Int,
        cameraGranted: Boolean = false,
        shizukuLabel: String? = null,
    ): String =
        buildString {
            appendLine("AnyClick Agent — Diagnóstico Local (somente leitura)")
            appendLine("Versão: ${diag.appVersion}")
            appendLine("Sistema: ${diag.osVersion}")
            appendLine("Bateria: ${diag.batteryStatus}")
            appendLine("Rede: ${diag.networkStatus}")
            appendLine("Armazenamento: ${diag.storageFreeBucket}")
            appendLine("Permissões principais ativas: ${diag.grantedPermissionsCount}/2")
            appendLine("Câmera (opcional): ${if (cameraGranted) "ativa" else "não concedida"}")
            shizukuLabel?.let { appendLine("Shizuku (opcional): $it") }
            appendLine("Skills ativas: $activeSkills/$totalSkills")
            appendLine("Chaves/segredos incluídos: nenhum")
        }

    private fun safeStart(context: Context, primary: Intent, fallback: Intent?) {
        try {
            context.startActivity(primary)
        } catch (_: RuntimeException) {
            fallback?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let {
                try {
                    context.startActivity(it)
                } catch (_: RuntimeException) {
                }
            }
        }
    }
}
