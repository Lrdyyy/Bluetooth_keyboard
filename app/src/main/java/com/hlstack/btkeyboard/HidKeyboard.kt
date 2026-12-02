package com.hlstack.btkeyboard

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.concurrent.Executors

/**
 * Makes the phone show up as a standard Bluetooth keyboard (HID Device profile).
 * Works with iPad, iPhone, Windows, macOS, Linux, Android TV, smart TVs — no app needed on the target.
 */
@SuppressLint("MissingPermission") // permissions are requested in MainActivity before use
class HidKeyboard(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val listener: Listener,
) {
    interface Listener {
        fun onRegistered(ok: Boolean)
        fun onConnectionChanged(device: BluetoothDevice?, state: Int)
        fun onError(msg: String)
    }

    private var hid: BluetoothHidDevice? = null
    var connected: BluetoothDevice? = null
        private set
    private val callbackExecutor = Executors.newSingleThreadExecutor()
    private val sendExecutor = Executors.newSingleThreadExecutor()

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            listener.onRegistered(registered)
            // Auto-reconnect to the last host if the system hands one back
            if (registered && pluggedDevice != null) hid?.connect(pluggedDevice)
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            connected = if (state == BluetoothProfile.STATE_CONNECTED) device
            else if (device == connected) null else connected
            listener.onConnectionChanged(device, state)
        }
    }

    fun start() {
        val ok = adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                hid = proxy as BluetoothHidDevice
                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "BT Keyboard", "Phone keyboard by HL Stack", "HL Stack",
                    BluetoothHidDevice.SUBCLASS1_KEYBOARD, DESCRIPTOR
                )
                val registered = hid!!.registerApp(sdp, null, null, callbackExecutor, callback)
                if (!registered) listener.onError(
                    "This phone refused to register as a keyboard. Some manufacturers disable the Bluetooth HID Device profile."
                )
            }
            override fun onServiceDisconnected(profile: Int) { hid = null }
        }, BluetoothProfile.HID_DEVICE)
        if (!ok) listener.onError("Bluetooth HID Device profile is not available on this phone.")
    }

    fun stop() {
        hid?.let {
            connected?.let { d -> it.disconnect(d) }
            it.unregisterApp()
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, it)
        }
        hid = null
        connected = null
    }

    fun connect(device: BluetoothDevice) {
        val h = hid ?: return listener.onError("Keyboard service not ready yet.")
        connected?.let { if (it != device) h.disconnect(it) }
        if (!h.connect(device)) listener.onError("Couldn't start connection to ${device.name}.")
    }

    fun disconnect() { connected?.let { hid?.disconnect(it) } }

    // ---------- Sending keys ----------

    /** Type a string (letters, numbers, symbols, newline, tab). */
    fun typeText(text: String) = text.forEach { ch ->
        val k = charToKey(ch) ?: return@forEach
        press(k.first, k.second)
    }

    /** Press and release one key with optional modifier bits. */
    fun press(keycode: Int, modifiers: Int = 0) {
        val d = connected ?: return
        val h = hid ?: return
        sendExecutor.execute {
            h.sendReport(d, REPORT_ID, report(modifiers, keycode))
            Thread.sleep(KEY_DELAY_MS)
            h.sendReport(d, REPORT_ID, report(0, 0))
            Thread.sleep(KEY_DELAY_MS)
        }
    }

    private fun report(mod: Int, key: Int) =
        byteArrayOf(mod.toByte(), 0, key.toByte(), 0, 0, 0, 0, 0)

    companion object {
        private const val REPORT_ID = 1
        private const val KEY_DELAY_MS = 8L

        // Modifier bits
        const val MOD_CTRL = 0x01
        const val MOD_SHIFT = 0x02
        const val MOD_ALT = 0x04   // Option on Mac/iPad
        const val MOD_GUI = 0x08   // Cmd on Mac/iPad, Windows key on PC

        // Special keycodes (USB HID usage table)
        const val KEY_ENTER = 0x28
        const val KEY_ESC = 0x29
        const val KEY_BACKSPACE = 0x2A
        const val KEY_TAB = 0x2B
        const val KEY_SPACE = 0x2C
        const val KEY_DELETE = 0x4C
        const val KEY_RIGHT = 0x4F
        const val KEY_LEFT = 0x50
        const val KEY_DOWN = 0x51
        const val KEY_UP = 0x52
        const val KEY_A = 0x04
        const val KEY_C = 0x06
        const val KEY_V = 0x19
        const val KEY_Z = 0x1D

        /** Standard boot-keyboard report descriptor (8 modifiers + 6 keys), Report ID 1. */
        private val DESCRIPTOR = byteArrayOf(
            0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01, 0x85.toByte(), REPORT_ID.toByte(),
            0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(), 0x15, 0x00, 0x25, 0x01,
            0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
            0x95.toByte(), 0x01, 0x75, 0x08, 0x81.toByte(), 0x01,
            0x95.toByte(), 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
            0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00,
            0xC0.toByte()
        )

        private const val UNSHIFTED = "-=[]\\;'`,./"
        private val UNSHIFTED_CODES = intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)
        private const val SHIFTED = "_+{}|:\"~<>?"
        private const val SHIFTED_DIGITS = "!@#$%^&*()" // on 1..0

        /** US layout: char -> (keycode, modifiers). */
        fun charToKey(c: Char): Pair<Int, Int>? = when (c) {
            in 'a'..'z' -> Pair(0x04 + (c - 'a'), 0)
            in 'A'..'Z' -> Pair(0x04 + (c - 'A'), MOD_SHIFT)
            in '1'..'9' -> Pair(0x1E + (c - '1'), 0)
            '0' -> Pair(0x27, 0)
            '\n' -> Pair(KEY_ENTER, 0)
            '\t' -> Pair(KEY_TAB, 0)
            ' ' -> Pair(KEY_SPACE, 0)
            else -> {
                UNSHIFTED.indexOf(c).takeIf { it >= 0 }?.let { Pair(UNSHIFTED_CODES[it], 0) }
                    ?: SHIFTED.indexOf(c).takeIf { it >= 0 }?.let { Pair(UNSHIFTED_CODES[it], MOD_SHIFT) }
                    ?: SHIFTED_DIGITS.indexOf(c).takeIf { it >= 0 }?.let { Pair(0x1E + it, MOD_SHIFT) }
                    ?: smartPunctuation(c)
            }
        }

        // Phone keyboards often insert curly quotes / dashes; map them to plain ASCII
        private fun smartPunctuation(c: Char): Pair<Int, Int>? = when (c) {
            '‘', '’' -> charToKey('\'')
            '“', '”' -> charToKey('"')
            '–', '—' -> charToKey('-')
            ' ' -> charToKey(' ')
            else -> null
        }
    }
}
