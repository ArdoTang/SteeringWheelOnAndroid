package com.example.steeringwheelonandroid.bluetooth

import kotlin.math.roundToInt

/**
 * Pure Gamepad HID report descriptor for the virtual "SnowRunner BT-Wheel":
 *   Report ID 0x01 - Gamepad (7 bytes: X, Rx, Ry, Z, Rz, 10 buttons + 6 pad bits, Hat Switch + 4 pad bits)
 */
object HidDescriptor {

    const val REPORT_ID_GAMEPAD = 0x01
    const val GAMEPAD_REPORT_SIZE = 7

    // --- Gamepad report (0x01) bytes 5..6 button bitmasks (Button 1..10) ---
    const val GP_BTN_A = 0x001      // Button 1  - A (確認 / 離合)
    const val GP_BTN_B = 0x002      // Button 2  - B (手煞車 / 取消)
    const val GP_BTN_X = 0x004      // Button 3  - X
    const val GP_BTN_Y = 0x008      // Button 4  - Y (快速絞盤)
    const val GP_BTN_LB = 0x010     // Button 5  - LB (功能組合鍵)
    const val GP_BTN_RB = 0x020     // Button 6  - RB (排檔離合器)
    const val GP_BTN_BACK = 0x040   // Button 7  - View / Back (地圖)
    const val GP_BTN_START = 0x080  // Button 8  - Menu / Start (選單)
    const val GP_BTN_L3 = 0x100     // Button 9  - L3 (左搖桿下壓)
    const val GP_BTN_R3 = 0x200     // Button 10 - R3 (右搖桿下壓：切換第一／第三人稱視角)

    // --- Gamepad Hat Switch (D-Pad) 數值定義 ---
    const val HAT_UP = 0
    const val HAT_UP_RIGHT = 1
    const val HAT_RIGHT = 2
    const val HAT_DOWN_RIGHT = 3
    const val HAT_DOWN = 4
    const val HAT_DOWN_LEFT = 5
    const val HAT_LEFT = 6
    const val HAT_UP_LEFT = 7
    const val HAT_CENTER = 8

    /** Pure Gamepad (0b0010 << 2 = 0x08). */
    const val DEVICE_SUBCLASS: Int = 0x02 shl 2 // 0x08

    /**
     * Pure Gamepad Report Descriptor (7 bytes payload):
     *  - 5 axes x 8 bit (X, Rx, Ry, Z, Rz)       = 5 bytes
     *  - 10 buttons x 1 bit + 6 bit padding      = 2 bytes (bytes 5..6)
     *  - Wait: Hat Switch placed before padding or at byte 7 -> let's keep 7 bytes clean:
     *    5 axes (5B) + 12 buttons (12b) + 1 Hat Switch (4b) = 7 bytes exact!
     */
    val REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x05, // Usage (Game Pad)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), 0x01, //   Report ID (1)

        // 5 Axes: X (Steering), Rx (Right Stick X), Ry (Right Stick Y), Z (Brake/LT), Rz (Throttle/RT)
        0x15, 0x81.toByte(), //   Logical Minimum (-127)
        0x25, 0x7F, //   Logical Maximum (127)
        0x75, 0x08, //   Report Size (8)
        0x95.toByte(), 0x05, //   Report Count (5)
        0x09, 0x30, //   Usage (X)  - Left Stick X (Steering)
        0x09, 0x33, //   Usage (Rx) - Right Stick X (Camera / Gear)
        0x09, 0x34, //   Usage (Ry) - Right Stick Y (Camera / Gear)
        0x09, 0x32, //   Usage (Z)  - Left Trigger (Brake)
        0x09, 0x35, //   Usage (Rz) - Right Trigger (Throttle)
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs)

        // 12 Buttons (12 bits -> Button 1..10 used, 11..12 spare)
        0x05, 0x09, //   Usage Page (Button)
        0x19, 0x01, //   Usage Minimum (Button 1)
        0x29, 0x0C, //   Usage Maximum (Button 12)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x01, //   Logical Maximum (1)
        0x75, 0x01, //   Report Size (1)
        0x95.toByte(), 0x0C, //   Report Count (12)
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs)

        // 1 Hat Switch (4 bits) -> completes 12 + 4 = 16 bits (2 bytes) cleanly
        0x05, 0x01, //   Usage Page (Generic Desktop)
        0x09, 0x39, //   Usage (Hat switch)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x07, //   Logical Maximum (7)
        0x35, 0x00, //   Physical Minimum (0)
        0x46, 0x3B, 0x01, // Physical Maximum (315)
        0x65, 0x14, //   Unit (Eng Rot: Angular Pos)
        0x75, 0x04, //   Report Size (4)
        0x95.toByte(), 0x01, //   Report Count (1)
        0x81.toByte(), 0x42, //   Input (Data, Var, Abs, Null)

        0xC0.toByte(), // End Collection
    )

    /** Converts a 0..100 percent pedal position to the HID axis range -127..127. */
    fun percentToAxis(percent: Float): Int {
        val p = percent.coerceIn(0f, 100f)
        return (-127f + 254f * (p / 100f)).roundToInt().coerceIn(-127, 127)
    }

    /** Converts a normalized -1..1 stick value to the HID axis range -127..127. */
    fun stickToAxis(value: Float): Int = (value.coerceIn(-1f, 1f) * 127f).roundToInt().coerceIn(-127, 127)

    private fun clampAxis(value: Int): Byte = value.coerceIn(-127, 127).toByte()

    /** 7-byte gamepad payload: X, Rx, Ry, Z, Rz, 12 buttons (low byte + high nibble), hat switch (high nibble of byte 6). */
    fun gamepadReport(
        steering: Int,
        rightX: Int,
        rightY: Int,
        brake: Int,
        throttle: Int,
        buttons: Int = 0,
        hat: Int = HAT_CENTER,
    ): ByteArray {
        val btnLow = buttons and 0xFF
        val btnHighNibble = (buttons shr 8) and 0x0F
        val hatNibble = (hat and 0x0F) shl 4
        return byteArrayOf(
            clampAxis(steering),
            clampAxis(rightX),
            clampAxis(rightY),
            clampAxis(brake),
            clampAxis(throttle),
            btnLow.toByte(),
            (btnHighNibble or hatNibble).toByte(),
        )
    }
}
