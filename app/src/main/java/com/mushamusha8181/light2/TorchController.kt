package com.mushamusha8181.light2

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Camera torch (flash) control.
 *
 * Strength support: on Android 13+ (API 33) devices whose flash unit exposes
 * more than one strength level, [setOn] uses
 * [CameraManager.turnOnTorchWithStrengthLevel]. The UI works with a unified
 * 5-step scale (1 = weakest, 5 = strongest); [deviceLevel] maps that scale
 * onto whatever range the device actually supports. Devices without strength
 * support simply get ON/OFF.
 *
 * Camera choice: every back-facing flash camera is scanned and the one
 * reporting the highest maximum strength level wins (first one wins ties).
 * Multi-camera devices can expose several back cameras (logical and
 * physical) sharing one flash unit, and strength control may only take
 * effect on one of them, so stopping at the first back camera can pick an
 * ID whose strength changes are silently ignored.
 *
 * A [CameraManager.TorchCallback] keeps the UI in sync when the torch state
 * changes outside this app (another app takes the camera, the system turns
 * the torch off, ...). Call [close] when done.
 *
 * No CAMERA runtime permission is needed for torch mode.
 */
class TorchController(context: Context) {

    /** Notified (on the main thread) when the hardware torch state changes. */
    interface Listener {
        fun onTorchStateChanged(on: Boolean)
        fun onTorchUnavailable()
    }

    var listener: Listener? = null

    private val cameraManager =
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var cameraId: String? = null

    /** True when the device has a usable flash unit. */
    val hasFlash: Boolean

    /** Maximum strength level reported by the device (1 = ON/OFF only). */
    val maxStrengthLevel: Int

    /** True when the torch brightness can be adjusted in steps. */
    val strengthSupported: Boolean
        get() = maxStrengthLevel > 1

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) listener?.onTorchStateChanged(enabled)
        }

        override fun onTorchModeUnavailable(id: String) {
            if (id == cameraId) listener?.onTorchUnavailable()
        }
    }

    init {
        // Scan ALL flash cameras instead of stopping at the first back one:
        // among back-facing flash cameras, pick the highest reported maximum
        // strength level (strictly greater replaces, so ties keep the first).
        // Non-back flash cameras are only a fallback when no back flash
        // exists, chosen by the same rule.
        var bestBackId: String? = null
        var bestBackMax = 0
        var bestOtherId: String? = null
        var bestOtherMax = 0
        try {
            for (candidate in cameraManager.cameraIdList) {
                try {
                    val chars = cameraManager.getCameraCharacteristics(candidate)
                    if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true) continue
                    val candidateMax =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            chars.get(
                                CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL
                            ) ?: 1
                        } else {
                            1
                        }.coerceAtLeast(1)
                    val isBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                        CameraCharacteristics.LENS_FACING_BACK
                    if (isBack) {
                        if (bestBackId == null || candidateMax > bestBackMax) {
                            bestBackId = candidate
                            bestBackMax = candidateMax
                        }
                    } else if (bestOtherId == null || candidateMax > bestOtherMax) {
                        bestOtherId = candidate
                        bestOtherMax = candidateMax
                    }
                } catch (e: Exception) {
                    // One unreadable camera must not abort the whole scan.
                    continue
                }
            }
        } catch (e: Exception) {
            // Camera service unavailable: treat as no flash.
        }
        cameraId = bestBackId ?: bestOtherId
        hasFlash = cameraId != null
        maxStrengthLevel = maxOf(1, if (bestBackId != null) bestBackMax else bestOtherMax)
        if (hasFlash) {
            try {
                @Suppress("DEPRECATION") // Handler overload works back to minSdk 26.
                cameraManager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            } catch (e: Exception) {
                // State sync is best-effort; direct control still works.
            }
        }
    }

    /**
     * Maps the unified UI scale (1..5) to a device strength level, spreading
     * the steps across the whole device range so level 1 is the device
     * minimum and level 5 is the device maximum.
     */
    fun deviceLevel(uiLevel: Int): Int {
        if (!strengthSupported) return 1
        val fraction = (uiLevel.coerceIn(1, 5) - 1) / 4.0
        val scaled = 1 + Math.round(fraction * (maxStrengthLevel - 1)).toInt()
        return scaled.coerceIn(1, maxStrengthLevel)
    }

    /**
     * Turns the torch on/off. When turning on with strength support, the
     * strength for [uiLevel] (1..5) is applied; otherwise plain ON/OFF.
     * Calling this while already on re-applies the strength (intensity
     * change while lit). Returns false if the hardware rejected the request
     * (e.g. the camera is held by another app), so the UI never claims the
     * torch is on when it is not.
     */
    fun setOn(on: Boolean, uiLevel: Int): Boolean {
        val id = cameraId ?: return false
        return try {
            if (on && strengthSupported &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                cameraManager.turnOnTorchWithStrengthLevel(id, deviceLevel(uiLevel))
            } else {
                cameraManager.setTorchMode(id, on)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Unregisters the state callback. The torch itself is left as-is. */
    fun close() {
        listener = null
        try {
            cameraManager.unregisterTorchCallback(callback)
        } catch (e: Exception) {
            // Nothing to clean up if registration never succeeded.
        }
    }
}
