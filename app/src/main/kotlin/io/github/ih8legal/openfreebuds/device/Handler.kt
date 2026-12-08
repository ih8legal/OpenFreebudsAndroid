package io.github.ih8legal.openfreebuds.device

import android.util.Log
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout

/** One feature of the Huawei protocol (ANC, battery, gestures...). Port of `OfbDriverHandlerHuawei`. */
abstract class Handler(val id: String) {
    lateinit var session: HuaweiSession

    /** Commands whose packets are routed to [onPackage]. */
    open val commands: Set<Int> = emptySet()

    /** Commands the device sends that should be dropped silently. */
    open val ignored: Set<Int> = emptySet()

    /** Core handlers are initialised before the session is reported as usable. */
    open val core: Boolean = false

    open val initTimeoutMs: Long = 3000
    open val initAttempts: Int = 3

    var initSucceeded: Boolean = false
        private set

    open suspend fun onInit() {}

    open suspend fun onPackage(packet: HuaweiPacket) {}

    suspend fun init() {
        var attempt = 0
        while (attempt < initAttempts) {
            try {
                withTimeout(initTimeoutMs) { onInit() }
                initSucceeded = true
                return
            } catch (e: CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) {
                    attempt++
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.d("OfbHandler", "init of $id failed (attempt $attempt)", e)
                attempt++
            }
        }
        Log.i("OfbHandler", "Can't initialise \"$id\", skipping")
    }

    protected suspend fun send(packet: HuaweiPacket) = session.send(packet)

    protected fun update(block: (DeviceState) -> DeviceState) = session.update(block)
}

/** Signed value of a one byte parameter, or null when the parameter has another size. */
internal fun ByteArray.singleSigned(): Int? = if (size == 1) this[0].toInt() else null

internal fun ByteArray.singleUnsigned(): Int? = if (size == 1) this[0].toInt() and 0xFF else null
