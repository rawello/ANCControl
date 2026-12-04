package com.rawello.anccontrol

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

object AncController {
    enum class Mode(val label: String, val commandBytes: ByteArray) {
        OFF("Выкл", byteArrayOf(0x00, 0x00)),
        ANC("Шумоподавление", byteArrayOf(0x01, 0xFF.toByte())),
        AWARENESS("Прозрачность", byteArrayOf(0x02, 0xFF.toByte()))
    }

    private const val PREFS_NAME = "anc_prefs"
    private const val KEY_MODE = "current_mode"
    private const val SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"

    // Наушники Huawei/Honor на протоколе MBB (SPP), поддерживающие переключение ANC
    private val supportedModels = listOf(
        "FreeBuds Studio",
        "FreeBuds Pro",
        "FreeBuds Pro 2",
        "FreeBuds Pro 3",
        "FreeBuds Pro 4",
        "FreeBuds Pro 5",
        "FreeBuds 4i",
        "FreeBuds 5i",
        "FreeBuds 6i",
        "FreeBuds 7i",
        "FreeBuds 5",
        "FreeBuds 6",
        "FreeBuds SE",
        "FreeBuds SE 2",
        "FreeClip",
        "Honor Earbuds"
    )

    private var bluetoothSocket: BluetoothSocket? = null

    @Suppress("DEPRECATION")
    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        BluetoothAdapter.getDefaultAdapter()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMode(context: Context): Mode {
        val ordinal = prefs(context).getInt(KEY_MODE, 0)
        return Mode.entries.getOrElse(ordinal) { Mode.OFF }
    }

    fun nextMode(context: Context): Mode {
        val next = Mode.entries[(getMode(context).ordinal + 1) % Mode.entries.size]
        setMode(context, next)
        return next
    }

    fun setMode(context: Context, mode: Mode, onResult: ((Boolean) -> Unit)? = null) {
        prefs(context).edit().putInt(KEY_MODE, mode.ordinal).apply()
        sendCommand(context.applicationContext, mode, onResult)
    }

    @SuppressLint("MissingPermission")
    fun hasPermissions(context: Context): Boolean {
        val permissions = listOf(
            android.Manifest.permission.BLUETOOTH_CONNECT,
            android.Manifest.permission.POST_NOTIFICATIONS
        )
        return permissions.all {
            context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    private fun findSupportedDevice(): BluetoothDevice? {
        val pairedDevices: Set<BluetoothDevice>? = bluetoothAdapter?.bondedDevices
        pairedDevices?.forEach { device ->
            val name = device.name ?: return@forEach
            if (supportedModels.any { model -> name.contains(model, ignoreCase = true) }) {
                return device
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun sendCommand(context: Context, mode: Mode, onResult: ((Boolean) -> Unit)?) {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            onResult?.let { result -> notifyMain(result, false) }
            return
        }

        val device = findSupportedDevice()
        if (device == null) {
            onResult?.let { result -> notifyMain(result, false) }
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val success = try {
                if (bluetoothSocket == null || bluetoothSocket?.isConnected != true) {
                    bluetoothSocket = device.createRfcommSocketToServiceRecord(UUID.fromString(SPP_UUID))
                    bluetoothSocket?.connect()
                }
                val command = MbbCommand(43, 4, mapOf(1 to mode.commandBytes))
                bluetoothSocket!!.outputStream.write(command.toBytes())
                true
            } catch (e: IOException) {
                bluetoothSocket?.close()
                bluetoothSocket = null
                false
            }
            onResult?.let { result -> notifyMain(result, success) }
        }
    }

    private fun notifyMain(onResult: (Boolean) -> Unit, success: Boolean) {
        CoroutineScope(Dispatchers.Main).launch { onResult(success) }
    }
}
