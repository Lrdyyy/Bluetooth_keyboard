package com.hlstack.btkeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.hlstack.btkeyboard.HidKeyboard.Companion as K

@SuppressLint("MissingPermission", "SetTextI18n")
class MainActivity : Activity(), HidKeyboard.Listener {

    private lateinit var adapter: BluetoothAdapter
    private var keyboard: HidKeyboard? = null

    private lateinit var status: TextView
    private lateinit var deviceList: LinearLayout
    private lateinit var input: EditText
    private var suppressWatcher = false

    // ---------------- Lifecycle ----------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = getSystemService(BluetoothManager::class.java).adapter
            ?: return toast("This device has no Bluetooth").also { finish() }
        buildUi()
        if (hasPermissions()) startKeyboard() else requestPermissions(neededPermissions(), REQ_PERMS)
    }

    override fun onDestroy() {
        keyboard?.stop()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (code == REQ_PERMS && hasPermissions()) startKeyboard()
        else status.text = "Bluetooth permission is required. Allow it in Settings > Apps > BT Keyboard."
    }

    private fun neededPermissions() =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        else emptyArray()

    private fun hasPermissions() = neededPermissions().all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun startKeyboard() {
        if (!adapter.isEnabled) {
            startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE)
            return
        }
        status.text = "Starting keyboard service…"
        keyboard = HidKeyboard(this, adapter, this).also { it.start() }
        refreshDevices()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_ENABLE && adapter.isEnabled) startKeyboard()
    }

    // ---------------- HidKeyboard.Listener ----------------

    override fun onRegistered(ok: Boolean) = runOnUiThread {
        status.text = if (ok)
            "Ready. Tap a paired device below, or tap \"Make discoverable\" and pair from the other device's Bluetooth settings."
        else "Keyboard service stopped."
    }

    override fun onConnectionChanged(device: BluetoothDevice?, state: Int) = runOnUiThread {
        val name = device?.name ?: "device"
        status.text = when (state) {
            BluetoothProfile.STATE_CONNECTED -> "✅ Connected to $name — start typing below"
            BluetoothProfile.STATE_CONNECTING -> "Connecting to $name…"
            BluetoothProfile.STATE_DISCONNECTING -> "Disconnecting…"
            else -> "Disconnected. Tap a device to reconnect."
        }
        status.setTextColor(if (state == BluetoothProfile.STATE_CONNECTED) Color.rgb(0, 160, 90) else Color.LTGRAY)
        refreshDevices()
        if (state == BluetoothProfile.STATE_CONNECTED) input.requestFocus()
    }

    override fun onError(msg: String) = runOnUiThread { status.text = "⚠️ $msg" }

    // ---------------- UI ----------------

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(8))
            setBackgroundColor(Color.rgb(18, 18, 24))
        }

        root.addView(TextView(this).apply {
            text = "BT Keyboard"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(6), 0, dp(10))
        }
        root.addView(status)

        root.addView(row(
            btn("Make discoverable") {
                startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120))
            },
            btn("Refresh") { refreshDevices() },
            btn("Disconnect") { keyboard?.disconnect() },
        ))

        root.addView(label("Paired devices"))
        deviceList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(deviceList) },
            LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        root.addView(label("Type here — every key goes straight to the connected device"))
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 2
            maxLines = 4
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            hint = "Start typing…"
            setBackgroundColor(Color.rgb(36, 36, 48))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addTextChangedListener(watcher)
        }
        root.addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // Special keys
        root.addView(row(
            key("Esc") { keyboard?.press(K.KEY_ESC) },
            key("Tab") { keyboard?.press(K.KEY_TAB) },
            key("⌫") { keyboard?.press(K.KEY_BACKSPACE) },
            key("Del") { keyboard?.press(K.KEY_DELETE) },
            key("⏎") { keyboard?.press(K.KEY_ENTER) },
        ))
        root.addView(row(
            key("←") { keyboard?.press(K.KEY_LEFT) },
            key("↑") { keyboard?.press(K.KEY_UP) },
            key("↓") { keyboard?.press(K.KEY_DOWN) },
            key("→") { keyboard?.press(K.KEY_RIGHT) },
            key("Clear") { clearInput() },
        ))
        // Shortcuts: Cmd on iPad/Mac, Ctrl on Windows
        root.addView(row(
            key("⌘C") { keyboard?.press(K.KEY_C, K.MOD_GUI) },
            key("⌘V") { keyboard?.press(K.KEY_V, K.MOD_GUI) },
            key("Ctrl+C") { keyboard?.press(K.KEY_C, K.MOD_CTRL) },
            key("Ctrl+V") { keyboard?.press(K.KEY_V, K.MOD_CTRL) },
            key("⌘Space") { keyboard?.press(K.KEY_SPACE, K.MOD_GUI) },
        ))

        setContentView(root)
    }

    /** Mirrors edits in the text box to the connected device (handles typing, autocorrect, deletes). */
    private val watcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun afterTextChanged(s: Editable?) {}
        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            if (suppressWatcher) return
            val kb = keyboard ?: return
            if (kb.connected == null) return
            repeat(before) { kb.press(K.KEY_BACKSPACE) }
            if (count > 0) kb.typeText(s.subSequence(start, start + count).toString())
        }
    }

    private fun clearInput() {
        suppressWatcher = true
        input.setText("")
        suppressWatcher = false
    }

    private fun refreshDevices() {
        deviceList.removeAllViews()
        val bonded = if (hasPermissions()) adapter.bondedDevices.orEmpty() else emptySet()
        if (bonded.isEmpty()) {
            deviceList.addView(TextView(this).apply {
                text = "No paired devices yet. Tap \"Make discoverable\", then on your iPad/laptop open Bluetooth settings and pick this phone."
                setTextColor(Color.GRAY)
            })
        }
        bonded.sortedBy { it.name ?: "" }.forEach { d ->
            val isConnected = d == keyboard?.connected
            deviceList.addView(Button(this).apply {
                text = (if (isConnected) "✅ " else "") + (d.name ?: d.address)
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener { keyboard?.connect(d) }
            })
        }
    }

    // ---------------- helpers ----------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun label(t: String) = TextView(this).apply {
        text = t
        textSize = 12f
        setTextColor(Color.GRAY)
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun btn(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 12f
        setOnClickListener { onClick() }
    }

    private fun key(t: String, onClick: () -> Unit) = btn(t, onClick).apply {
        textSize = 13f
        setPadding(0, 0, 0, 0)
    }

    private fun row(vararg views: Button) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
    }

    companion object {
        private const val REQ_PERMS = 1
        private const val REQ_ENABLE = 2
    }
}
