package eu.depau.etchdroid.utils

import android.content.Context
import android.net.Uri
import eu.depau.etchdroid.massstorage.IUsbMassStorageDeviceDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

// UF2 (https://github.com/microsoft/uf2) is microcontroller firmware in 512-byte blocks. Its
// bootloaders show up as a USB drive and flash every UF2 block written to it, at any address,
// then restart into the new firmware, so writing the file to the drive raw is enough.
private const val UF2_BLOCK_SIZE = 512
private const val UF2_MAGIC_START0 = 0x0A324655
private const val UF2_MAGIC_START1 = 0x9E5D5157.toInt()
private const val UF2_MAGIC_END = 0x0AB16F30

/** Raspberry Pi RP2040 and RP2350 in BOOTSEL mode, as "vid:pid". */
private val UF2_BOOTLOADERS = setOf("2e8a:0003", "2e8a:000f")

/** Whether [block], the first bytes of a file, is a UF2 block. */
fun isUf2Block(block: ByteArray): Boolean {
    if (block.size < UF2_BLOCK_SIZE) return false
    val buffer = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
    return buffer.getInt(0) == UF2_MAGIC_START0 &&
            buffer.getInt(4) == UF2_MAGIC_START1 &&
            buffer.getInt(UF2_BLOCK_SIZE - 4) == UF2_MAGIC_END
}

/** Whether this file is UF2 firmware. False when it can't be read. */
suspend fun Uri.isUf2(context: Context): Boolean = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openInputStream(this@isUf2)?.use { stream ->
            val block = ByteArray(UF2_BLOCK_SIZE)
            var read = 0
            while (read < block.size) {
                val n = stream.read(block, read, block.size - read)
                if (n < 0) break
                read += n
            }
            read == block.size && isUf2Block(block)
        } ?: false
    } catch (_: Exception) {
        false
    }
}

/** Whether this device is a UF2 bootloader that EtchDroid knows. Others exist. */
val IUsbMassStorageDeviceDescriptor.isUf2Bootloader: Boolean
    get() = vidpid in UF2_BOOTLOADERS
