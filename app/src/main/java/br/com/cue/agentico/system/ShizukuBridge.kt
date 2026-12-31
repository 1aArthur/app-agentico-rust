package br.com.cue.agentico.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

data class ShizukuSnapshot(
    val installed: Boolean = false,
    val binderAlive: Boolean = false,
    val permissionGranted: Boolean = false,
    val preV11: Boolean = false,
    val uid: Int? = null,
    val lastMessage: String? = null,
) {
    val privilegeModeLabelPt: String
        get() = when {
            !installed -> "Shizuku não instalado"
            !binderAlive -> "Serviço parado"
            preV11 -> "Versão antiga (< v11)"
            !permissionGranted -> "Aguardando autorização"
            uid == 0 -> "Conectado · Root"
            uid == 2000 -> "Conectado · ADB (shell)"
            else -> "Conectado · Autorizado"
        }

    val isReady: Boolean
        get() = binderAlive && !preV11 && permissionGranted
}

/**
 * Ponte oficial e segura para o SDK Shizuku (`dev.rikka.shizuku:api`).
 *
 * Gerencia exclusivamente a detecção de instalação, o estado do binder,
 * o pedido explícito de permissão ao usuário e a abertura do app Shizuku.
 * Não executa shell arbitrário nem contorna políticas de segurança.
 */
object ShizukuBridge {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE_PERMISSION = 4219

    private var appContext: Context? = null
    private var initialized = false

    private val _state = MutableStateFlow(ShizukuSnapshot())
    val state: StateFlow<ShizukuSnapshot> = _state.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh(appContext, message = "Serviço Shizuku conectado.")
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refresh(appContext, message = "Serviço Shizuku encerrado ou desconectado.")
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_PERMISSION) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            refresh(
                context = appContext,
                message = if (granted) {
                    "Permissão Shizuku concedida com sucesso."
                } else {
                    "Permissão Shizuku negada pelo usuário."
                },
            )
        }
    }

    @Synchronized
    fun attach(context: Context) {
        appContext = context.applicationContext
        if (!initialized) {
            initialized = true
            runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
            runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
            runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
        }
        refresh(appContext)
    }

    @Synchronized
    fun detach() {
        if (!initialized) return
        initialized = false
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
    }

    fun refresh(context: Context? = appContext, message: String? = null): ShizukuSnapshot {
        val ctx = context ?: appContext
        val installed = if (ctx != null) isShizukuInstalled(ctx) else _state.value.installed
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val preV11 = if (alive) runCatching { Shizuku.isPreV11() }.getOrDefault(false) else false
        val granted = if (alive && !preV11) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        } else {
            false
        }
        val uid = if (alive && granted) {
            runCatching { Shizuku.getUid() }.getOrNull()
        } else {
            null
        }
        val snap = ShizukuSnapshot(
            installed = installed,
            binderAlive = alive,
            permissionGranted = granted,
            preV11 = preV11,
            uid = uid,
            lastMessage = message ?: _state.value.lastMessage,
        )
        _state.value = snap
        return snap
    }

    /**
     * Solicita permissão Shizuku ao usuário via diálogo oficial.
     * Retorna uma mensagem descritiva do resultado imediato.
     */
    fun requestPermission(context: Context): String {
        val snap = refresh(context)
        return when {
            !snap.installed -> "Instale o aplicativo oficial Shizuku para usar este recurso opcional."
            !snap.binderAlive -> "Inicie o serviço dentro do app Shizuku primeiro e tente novamente."
            snap.preV11 -> "Atualize o app Shizuku (requer versão 11 ou superior)."
            snap.permissionGranted -> "Permissão Shizuku já está ativa."
            else -> runCatching {
                Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
                "Solicitação de permissão enviada ao Shizuku."
            }.getOrElse { err ->
                val detail = err.message?.takeIf { it.isNotBlank() } ?: "erro ao solicitar permissão"
                "Falha ao pedir permissão ao Shizuku: $detail"
            }
        }
    }

    fun openManagerApp(context: Context): Boolean {
        val launch = runCatching {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        }.getOrNull() ?: return false
        return runCatching {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)
}
