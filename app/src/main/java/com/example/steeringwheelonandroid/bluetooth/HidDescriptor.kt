package com.example.steeringwheelonandroid.bluetooth

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Composite HID report descriptor for the virtual "SnowRunner BT-Wheel":
 *   Report ID 0x01 - Gamepad  (4 bytes: X, Z, Rz, 8 buttons)
 *   Report ID 0x02 - Keyboard (8 bytes: modifiers, reserved, 6 keycodes)
 *   Report ID 0x03 - Mouse    (3 bytes: buttons, relative X, relative Y)
 *
 * All report payload builders return bytes WITHOUT the leading report ID; the report ID is
 * passed separately to [android.bluetooth.BluetoothHidDevice.sendReport].
 */
object HidDescriptor {

    const val REPORT_ID_GAMEPAD = 0x01
    const val REPORT_ID_KEYBOARD = 0x02
    const val REPORT_ID_MOUSE = 0x03

    const val GAMEPAD_REPORT_SIZE = 4
    const val KEYBOARD_REPORT_SIZE = 8
    const val MOUSE_REPORT_SIZE = 3
    const val KEYBOARD_MAX_KEYS = 6

    // --- HID Keyboard/Keypad usage page (0x07) keycodes (zero-based IDs) ---
    const val KEY_A = 0x04
    const val KEY_C = 0x06
    const val KEY_E = 0x08
    const val KEY_F = 0x09
    const val KEY_I = 0x0C
    const val KEY_L = 0x0F
    const val KEY_M = 0x10
    const val KEY_Q = 0x14
    const val KEY_V = 0x19
    const val KEY_1 = 0x1E
    const val KEY_2 = 0x1F
    const val KEY_3 = 0x20
    const val KEY_4 = 0x21
    const val KEY_ENTER = 0x28
    const val KEY_ESC = 0x29
    const val KEY_SPACE = 0x2C
    const val KEY_RIGHT = 0x4F
    const val KEY_LEFT = 0x50
    const val KEY_DOWN = 0x51
    const val KEY_UP = 0x52

    // --- Modifier bits (byte 0 of the keyboard report) ---
    const val MODIFIER_NONE = 0x00
    const val MODIFIER_LEFT_CTRL = 0x01
    const val MODIFIER_LEFT_SHIFT = 0x02
    const val MODIFIER_LEFT_ALT = 0x04
    const val MODIFIER_LEFT_GUI = 0x08

    /**
     * HID spec 1.11 section 4.2 HIDDeviceSubclass byte:
     * bits 7-6 = combo (keyboard + pointing device), bits 5-2 = gamepad (0b0010).
     */
    const val DEVICE_SUBCLASS: Int = 0xC0 or (0x02 shl 2) // 0xC8

    /**
     * Report descriptor: Gamepad + Keyboard + Mouse.
     *
     * Payload sizes derived from Report Size x Report Count:
     *  - Gamepad : 3 axes x 8 bit + 8 buttons x 1 bit                 = 4 bytes
     *  - Keyboard: 8 modifiers x 1 bit + 1 reserved byte + 6 keys x 8 = 8 bytes
     *  - Mouse   : 3 buttons x 1 bit + 5 pad bits + 2 axes x 8 bit    = 3 bytes
     */
    val REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
        // ---------------- Gamepad (Report ID 0x01) ----------------
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x05, // Usage (Game Pad)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), 0x01, //   Report ID (1)
        0x15, 0x81.toByte(), //   Logical Minimum (-127)
        0x25, 0x7F, //   Logical Maximum (127)
        0x75, 0x08, //   Report Size (8)
        0x95.toByte(), 0x03, //   Report Count (3)
        0x09, 0x30, //   Usage (X)  - steering
        0x09, 0x32, //   Usage (Z)  - brake
        0x09, 0x35, //   Usage (Rz) - throttle
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs)
        0x05, 0x09, //   Usage Page (Button)
        0x19, 0x01, //   Usage Minimum (Button 1)
        0x29, 0x08, //   Usage Maximum (Button 8)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x01, //   Logical Maximum (1)
        0x75, 0x01, //   Report Size (1)
        0x95.toByte(), 0x08, //   Report Count (8)
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs)
        0xC0.toByte(), // End Collection

        // ---------------- Keyboard (Report ID 0x02) ----------------
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), 0x02, //   Report ID (2)
        0x05, 0x07, //   Usage Page (Keyboard/Keypad)
        0x19, 0xE0.toByte(), //   Usage Minimum (Left Control)
        0x29, 0xE7.toByte(), //   Usage Maximum (Right GUI)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x01, //   Logical Maximum (1)
        0x75, 0x01, //   Report Size (1)
        0x95.toByte(), 0x08, //   Report Count (8)
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs) - modifiers
        0x95.toByte(), 0x01, //   Report Count (1)
        0x75, 0x08, //   Report Size (8)
        0x81.toByte(), 0x01, //   Input (Const) - reserved byte
        0x95.toByte(), 0x06, //   Report Count (6)
        0x75, 0x08, //   Report Size (8)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x65, //   Logical Maximum (101)
        0x05, 0x07, //   Usage Page (Keyboard/Keypad)
        0x19, 0x00, //   Usage Minimum (0)
        0x29, 0x65, //   Usage Maximum (101)
        0x81.toByte(), 0x00, //   Input (Data, Array, Abs) - keycode array
        0xC0.toByte(), // End Collection

        // ---------------- Mouse (Report ID 0x03) ----------------
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x02, // Usage (Mouse)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), 0x03, //   Report ID (3)
        0x09, 0x01, //   Usage (Pointer)
        0xA1.toByte(), 0x00, //   Collection (Physical)
        0x05, 0x09, //     Usage Page (Button)
        0x19, 0x01, //     Usage Minimum (Button 1)
        0x29, 0x03, //     Usage Maximum (Button 3)
        0x15, 0x00, //     Logical Minimum (0)
        0x25, 0x01, //     Logical Maximum (1)
        0x95.toByte(), 0x03, //     Report Count (3)
        0x75, 0x01, //     Report Size (1)
        0x81.toByte(), 0x02, //     Input (Data, Var, Abs) - buttons
        0x95.toByte(), 0x01, //     Report Count (1)
        0x75, 0x05, //     Report Size (5)
        0x81.toByte(), 0x01, //     Input (Const) - padding
        0x05, 0x01, //     Usage Page (Generic Desktop)
        0x09, 0x30, //     Usage (X)
        0x09, 0x31, //     Usage (Y)
        0x15, 0x81.toByte(), //     Logical Minimum (-127)
        0x25, 0x7F, //     Logical Maximum (127)
        0x75, 0x08, //     Report Size (8)
        0x95.toByte(), 0x02, //     Report Count (2)
        0x81.toByte(), 0x06, //     Input (Data, Var, Rel)
        0xC0.toByte(), //   End Collection (Physical)
        0xC0.toByte(), // End Collection (Application)
    )

    /** Converts a 0..100 percent pedal position to the HID axis range -127..127. */
    fun percentToAxis(percent: Float): Int {
        val p = percent.coerceIn(0f, 100f)
        return (-127f + 254f * (p / 100f)).roundToInt().coerceIn(-127, 127)
    }

    /** Converts a normalized -1..1 steering value to the HID axis range -127..127. */
    fun steeringToAxis(value: Float): Int = (value.coerceIn(-1f, 1f) * 127f).roundToInt().coerceIn(-127, 127)

    private fun clampAxis(value: Int): Byte = value.coerceIn(-127, 127).toByte()

    /** 4-byte gamepad payload: X (steering), Z (brake), Rz (throttle), buttons bitmask. */
    fun gamepadReport(
        steering: Int,
        brake: Int,
        throttle: Int,
        buttons: Int = 0,
    ): ByteArray = byteArrayOf(
        clampAxis(steering),
        clampAxis(brake),
        clampAxis(throttle),
        (buttons and 0xFF).toByte(),
    )

    /**
     * 8-byte keyboard payload: modifiers, reserved 0x00, then up to six keycodes (zero padded).
     */
    fun keyboardReport(
        keycodes: IntArray = IntArray(0),
        modifiers: Int = MODIFIER_NONE,
    ): ByteArray {
        val report = ByteArray(KEYBOARD_REPORT_SIZE)
        report[0] = (modifiers and 0xFF).toByte()
        report[1] = 0x00
        var slot = 2
        for (key in keycodes) {
            if (slot >= KEYBOARD_REPORT_SIZE) break
            val code = key and 0xFF
            if (code == 0) continue
            report[slot++] = code.toByte()
        }
        return report
    }

    /** Convenience overload for a single held key. */
    fun keyboardReport(keycode: Int, modifiers: Int = MODIFIER_NONE): ByteArray =
        keyboardReport(intArrayOf(keycode), modifiers)

    /** 3-byte mouse payload: buttons bitmask, relative X, relative Y. */
    fun mouseReport(
        deltaX: Int,
        deltaY: Int,
        buttons: Int = 0,
    ): ByteArray = byteArrayOf(
        (buttons and 0x07).toByte(),
        clampAxis(deltaX),
        clampAxis(deltaY),
    )

    /** True when a relative delta is outside the single-report range and must be accumulated. */
    fun isAxisOverflow(delta: Int): Boolean = abs(delta) > 127
}
