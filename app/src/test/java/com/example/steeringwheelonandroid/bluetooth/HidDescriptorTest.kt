package com.example.steeringwheelonandroid.bluetooth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorTest {

    @Test
    fun reportSize_matchesPureGamepadSpec() {
        assertEquals(7, HidDescriptor.GAMEPAD_REPORT_SIZE)
        assertEquals(0x01, HidDescriptor.REPORT_ID_GAMEPAD)
        assertEquals(0x08, HidDescriptor.DEVICE_SUBCLASS)

        // Neutral center state: all axes 0, pedals -127, buttons 0, hat center (8 -> high nibble 0x80)
        val neutral = HidDescriptor.gamepadReport(
            steering = 0,
            rightX = 0,
            rightY = 0,
            brake = -127,
            throttle = -127,
            buttons = 0,
            hat = HidDescriptor.HAT_CENTER,
        )
        assertArrayEquals(
            byteArrayOf(0, 0, 0, -127, -127, 0x00, 0x80.toByte()),
            neutral,
        )
    }

    @Test
    fun gamepadReport_clampsAxesAndPacksButtonsAndHat() {
        // Clamp out-of-range axes to [-127, 127], set all 12 buttons (0xFFF), and Hat Left (6 -> 0x60)
        val report = HidDescriptor.gamepadReport(
            steering = 200,
            rightX = -200,
            rightY = 50,
            brake = 150,
            throttle = -150,
            buttons = 0x1FFF,
            hat = HidDescriptor.HAT_LEFT,
        )
        assertEquals(127, report[0].toInt())
        assertEquals(-127, report[1].toInt())
        assertEquals(50, report[2].toInt())
        assertEquals(127, report[3].toInt())
        assertEquals(-127, report[4].toInt())
        assertEquals(0xFF.toByte(), report[5])
        // Low nibble = buttons 9..12 (0x0F), High nibble = HAT_LEFT (6 << 4 = 0x60) -> 0x6F
        assertEquals(0x6F.toByte(), report[6])
    }

    @Test
    fun buttonBitmasks_matchExpectedBitPositions() {
        assertEquals(0x001, HidDescriptor.GP_BTN_A)
        assertEquals(0x002, HidDescriptor.GP_BTN_B)
        assertEquals(0x004, HidDescriptor.GP_BTN_X)
        assertEquals(0x008, HidDescriptor.GP_BTN_Y)
        assertEquals(0x010, HidDescriptor.GP_BTN_LB)
        assertEquals(0x020, HidDescriptor.GP_BTN_RB)
        assertEquals(0x040, HidDescriptor.GP_BTN_BACK)
        assertEquals(0x080, HidDescriptor.GP_BTN_START)
        assertEquals(0x100, HidDescriptor.GP_BTN_L3)
        assertEquals(0x200, HidDescriptor.GP_BTN_R3)

        val r3Report = HidDescriptor.gamepadReport(
            steering = 0,
            rightX = 0,
            rightY = 0,
            brake = -127,
            throttle = -127,
            buttons = HidDescriptor.GP_BTN_R3,
            hat = HidDescriptor.HAT_CENTER,
        )
        assertEquals(0x00.toByte(), r3Report[5])
        // GP_BTN_R3 (0x200 >> 8 = 0x02) | HAT_CENTER (8 << 4 = 0x80) = 0x82
        assertEquals(0x82.toByte(), r3Report[6])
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
    fun stickToAxis_mapsMinusOneToPlusOne() {
        assertEquals(-127, HidDescriptor.stickToAxis(-1f))
        assertEquals(0, HidDescriptor.stickToAxis(0f))
        assertEquals(127, HidDescriptor.stickToAxis(1f))
        assertEquals(127, HidDescriptor.stickToAxis(1.5f))
        assertEquals(-127, HidDescriptor.stickToAxis(-1.5f))
    }

    @Test
    fun reportDescriptor_declaresSingleGamepadCollectionAndBalancedTags() {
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
        assertEquals(listOf(HidDescriptor.REPORT_ID_GAMEPAD), reportIds)
        assertEquals(collectionsOpened, collectionsClosed)
        assertEquals(1, collectionsOpened)
        assertTrue(descriptor.size < 2048)
    }
}
