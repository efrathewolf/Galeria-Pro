package com.efrain.galeriapro

import android.os.SystemClock

/**
 * Sesión de desbloqueo de la app, solo en memoria.
 *
 * La app pide PIN o huella solo al abrirla desde cero o cuando lleva más de
 * 5 minutos en segundo plano. Navegar entre pantallas internas, girar el
 * teléfono o cambiar el modo oscuro (que recrea la Activity) no vuelve a
 * pedir la clave. Al morir el proceso la sesión se pierde y la app vuelve
 * a pedirla al abrirla.
 *
 * Se mide con elapsedRealtime para que cambiar la hora del teléfono no
 * afecte la gracia de 5 minutos.
 */
object AppLockSession {
    private const val GRACE_MS = 5 * 60 * 1000L

    private var unlocked = false
    private var backgroundSinceMs: Long = 0L

    /** True mientras se está mostrando el diálogo de huella/PIN del bloqueo de app. */
    var lockPromptActive: Boolean = false

    /** True si el observador de ProcessLifecycleOwner ya se registró en este proceso. */
    var observerRegistered: Boolean = false

    /** Sesión válida: desbloqueada y sin haber pasado más de 5 min en segundo plano. */
    fun isValid(): Boolean {
        if (!unlocked) return false
        if (backgroundSinceMs == 0L) return true
        return SystemClock.elapsedRealtime() - backgroundSinceMs < GRACE_MS
    }

    fun markUnlocked() {
        unlocked = true
        backgroundSinceMs = 0L
    }

    /** La app pasó a segundo plano de verdad (ninguna Activity visible). */
    fun markBackground() {
        if (unlocked && backgroundSinceMs == 0L) {
            backgroundSinceMs = SystemClock.elapsedRealtime()
        }
    }

    /** La app volvió a primer plano: si la gracia expiró, la sesión ya no vale. */
    fun markForeground() {
        if (!isValid()) {
            unlocked = false
            backgroundSinceMs = 0L
        }
    }
}
