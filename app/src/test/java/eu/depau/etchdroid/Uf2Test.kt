package eu.depau.etchdroid

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import eu.depau.etchdroid.utils.isUf2
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import tech.apter.junit.jupiter.robolectric.RobolectricExtension
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@ExtendWith(RobolectricExtension::class)
@Config(application = EtchDroidApplication::class)
class Uf2Test {
    /** One RP2040 flash block, as picotool writes them. */
    private fun uf2Block(endMagic: Int = 0x0AB16F30): ByteArray =
        ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x0A324655) // magicStart0
            putInt(0x9E5D5157.toInt()) // magicStart1
            putInt(0x00002000) // flags: familyID present
            putInt(0x10000000) // targetAddr
            putInt(256) // payloadSize
            putInt(0) // blockNo
            putInt(1) // numBlocks
            putInt(0xE48BFF56.toInt()) // familyID: RP2040
            putInt(508, endMagic)
        }.array()

    private fun isUf2(bytes: ByteArray): Boolean = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "image").apply { writeBytes(bytes) }
        Uri.fromFile(file).isUf2(context)
    }

    @Test
    fun detectsUf2ByContent() {
        setUpMockTelemetry()
        assertTrue(isUf2(uf2Block() + uf2Block()))
        // Disk images must keep their verification: an ISO or a block with a wrong end magic
        // (a file that merely starts like UF2) isn't firmware.
        assertFalse(isUf2(ByteArray(4096) { (it % 251).toByte() }))
        assertFalse(isUf2(uf2Block(endMagic = 0)))
        assertFalse(isUf2(uf2Block().copyOf(511)))
    }
}
