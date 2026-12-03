package eu.depau.etchdroid.utils.exception.base

import eu.depau.etchdroid.utils.ktexts.rootCause
import me.jahnen.libaums.libusbcommunication.LibusbError
import me.jahnen.libaums.libusbcommunication.LibusbException
import eu.depau.etchdroid.utils.TimeoutExpiredException
import eu.depau.etchdroid.utils.exception.FirmwareNotAcceptedException
import eu.depau.etchdroid.utils.exception.NotEnoughSpaceException
import eu.depau.etchdroid.utils.exception.UsbDriveTooLargeException

abstract class RecoverableException(message: String, cause: Throwable? = null) :
    EtchDroidException(message, cause)

val RecoverableException.isUnplugged: Boolean
    get() = rootCause is LibusbException && (rootCause as LibusbException).libusbError == LibusbError.NO_DEVICE

/**
 * A known non-app-fault: a recoverable EtchDroid error, a libusb hardware error, a drive the
 * image doesn't fit on or firmware the board didn't accept anywhere in the cause chain, unless
 * the chain also contains a programming error (NPE, IllegalArgument/IllegalState incl. coroutine
 * cancellation, IndexOutOfBounds, ClassCast), which the worker may have wrapped. Our own I/O
 * watchdog's timeout is a cancellation too, but it means the drive stopped responding. Such
 * failures are kept out of telemetry.
 */
fun Throwable?.isEnvironmentalFault(): Boolean {
    var t = this
    var environmental = false
    val seen = HashSet<Throwable>()
    while (t != null && seen.add(t)) {
        when (t) {
            // Before the IllegalStateException branch: it is a CancellationException
            is TimeoutExpiredException -> environmental = true
            is NullPointerException, is IllegalArgumentException, is IllegalStateException,
            is IndexOutOfBoundsException, is ClassCastException -> return false
            is RecoverableException, is LibusbException, is NotEnoughSpaceException,
            is UsbDriveTooLargeException, is FirmwareNotAcceptedException -> environmental = true
        }
        t = t.cause
    }
    return environmental
}
