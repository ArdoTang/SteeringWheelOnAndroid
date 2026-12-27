package com.example.steeringwheelonandroid.bluetooth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorTest {

    @Test
    fun reportSizes_matchReadme() {
        assertEquals(4, HidDescriptor.GAMEPAD_REPORT_SIZE)
        assertEquals(8, HidDescriptor.KEYBOARD_REPORT_SIZE)
        assertEquals(3, HidDescriptor.MOUSE_REPORT_SIZE)

        assertArrayEquals(byteArrayOf(0, -127, 127, 0), HidDescriptor.gamepadReport(0, -127, 127))
        assertEquals(8, HidDescriptor.keyboardReport().size)
        assertEquals(3, HidDescriptor.mouseReport(0, 0).size)
    }

    @Test
    fun gamepadReport_clampsAxesAndEncodesButtons() {
        val report = HidDescriptor.gamepadReport(200, -200, 10, 0x1FF)
        assertEquals(127, report[0].toInt())
        assertEquals(-127, report[1].toInt())
        assertEquals(10, report[2].toInt())
        assertEquals(0xFF.toByte(), report[3])
    }

    @Test
    fun keyboardReport_hasModifiersReservedAndSixKeys() {
        val keys = intArrayOf(0x10, 0x29, 0x28, 0x06, 0x08, 0x09, 0x0C)
        val report = HidDescriptor.keyboardReport(keys, HidDescriptor.MODIFIER_LEFT_SHIFT)
        assertEquals(HidDescriptor.MODIFIER_LEFT_SHIFT, report[0].toInt())
        assertEquals(0, report[1].toInt())
        val encoded = report.copyOfRange(2, 8).map { it.toInt() and 0xFF }
        assertEquals(listOf(0x10, 0x29, 0x28, 0x06, 0x08, 0x09), encoded)
    }

    @Test
    fun mouseReport_encodesButtonsAndRelativeDeltas() {
        val report = HidDescriptor.mouseReport(12, -34, 1)
        assertEquals(1, report[0].toInt())
        assertEquals(12, report[1].toInt())
        assertEquals(-34, report[2].toInt())
    }

    @Test
    fun percentToAxis_mapsZeroToMinus127And100ToPlus127() {
        assertEquals(-127, HidDescriptor.percentToAxis(0f))
        assertEquals(0, HidDescriptor.percentToAxis(50f))
        assertEquals(127, HidDescriptor.percentToAxis(100f))
        assertEquals(127, HidDescriptor.percentToAxis(150f))
        assertEquals(-127, HidDescriptor.percentToAxis(-5f))
    }

    @Test
    fun reportDescriptor_declaresThreeReportIdsAndBalancedCollections() {
        val descriptor = HidDescriptor.REPORT_DESCRIPTOR
        val reportIds = mutableListOf<Int>()
        var collectionsOpened = 0
        var collectionsClosed = 0
        var i = 0
        while (i < descriptor.size) {
            val prefix = descriptor[i].toInt() and 0xFF
            val size = prefix and 0x03
            val dataBytes = if (size == 3) 4 else size
            if (prefix == 0x85 && dataBytes >= 1) {
                reportIds += descriptor[i + 1].toInt() and 0xFF
            }
            if (prefix == 0xA1) collectionsOpened++
            if (prefix == 0xC0) collectionsClosed++
            i += 1 + dataBytes
        }
        assertEquals(descriptor.size, i)
        assertEquals(
            listOf(HidDescriptor.REPORT_ID_GAMEPAD, HidDescriptor.REPORT_ID_KEYBOARD, HidDescriptor.REPORT_ID_MOUSE),
            reportIds,
        )
        assertEquals(collectionsOpened, collectionsClosed)
        // Gamepad app, Keyboard app, Mouse app + Mouse physical pointer collection.
        assertEquals(4, collectionsOpened)
        assertTrue(descriptor.size < 2048)
    }

    @Test
    fun keycodes_matchReadmeTable() {
        assertEquals(0x10, HidDescriptor.KEY_M)
        assertEquals(0x29, HidDescriptor.KEY_ESC)
        assertEquals(0x52, HidDescriptor.KEY_UP)
        assertEquals(0x51, HidDescriptor.KEY_DOWN)
        assertEquals(0x50, HidDescriptor.KEY_LEFT)
        assertEquals(0x4F, HidDescriptor.KEY_RIGHT)
        assertEquals(0x28, HidDescriptor.KEY_ENTER)
        assertEquals(0x0F, HidDescriptor.KEY_L)
        assertEquals(0x0C, HidDescriptor.KEY_I)
        assertEquals(0x06, HidDescriptor.KEY_C)
        assertEquals(0x08, HidDescriptor.KEY_E)
        assertEquals(0x14, HidDescriptor.KEY_Q)
        assertEquals(0x09, HidDescriptor.KEY_F)
        assertEquals(0x2C, HidDescriptor.KEY_SPACE)
        assertEquals(0x1E, HidDescriptor.KEY_1)
        assertEquals(0x1F, HidDescriptor.KEY_2)
        assertEquals(0x20, HidDescriptor.KEY_3)
        assertEquals(0x21, HidDescriptor.KEY_4)
        assertEquals(0x19, HidDescriptor.KEY_V)
    }
}
