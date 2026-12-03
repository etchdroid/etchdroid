package eu.depau.etchdroid.utils.exception

import android.content.Context
import eu.depau.etchdroid.R
import eu.depau.etchdroid.utils.exception.base.FatalException
import kotlinx.parcelize.Parcelize

/** The UF2 bootloader didn't restart after the firmware was written: it ignored the file. */
@Parcelize
class FirmwareNotAcceptedException : FatalException("The board didn't restart after flashing") {
    override fun getUiMessage(context: Context): String {
        return context.getString(R.string.firmware_not_accepted)
    }
}
