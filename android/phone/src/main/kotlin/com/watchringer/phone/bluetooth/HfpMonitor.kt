package com.watchringer.phone.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

data class BondedHfpDevice(val address: String, val displayName: String, val isHfpConnected: Boolean) {
    val maskedSuffix: String
        get() = address.takeLast(5)
}

data class HfpSnapshot(
    val bluetoothEnabled: Boolean = false,
    val proxyConnected: Boolean = false,
    val selectedDeviceConnected: Boolean = false,
    val otherConnectedCount: Int = 0,
    val bondedDevices: List<BondedHfpDevice> = emptyList()
)

/**
 * Monitors public BluetoothProfile.HEADSET (HFP) state for the user-selected OnePlus Watch 4.
 * Never exports raw MAC addresses to logs.
 */
class HfpMonitor(private val context: Context, private val onSnapshotChanged: (HfpSnapshot) -> Unit) {
    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    @Volatile
    private var selectedAddress: String? = null

    @Volatile
    private var started = false

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HEADSET) {
                headsetProxy = proxy as? BluetoothHeadset
                refresh()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HEADSET) {
                headsetProxy = null
                refresh()
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothAdapter.ACTION_STATE_CHANGED -> refresh()
            }
        }
    }

    fun hasBluetoothPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED

    fun start(boundHfpAddress: String?) {
        selectedAddress = boundHfpAddress
        if (!started) {
            started = true
            val filter = IntentFilter().apply {
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        connectProxyIfPossible()
        refresh()
    }

    fun updateSelectedAddress(address: String?) {
        selectedAddress = address
        refresh()
    }

    fun connectProxyIfPossible() {
        val btAdapter = adapter ?: return
        if (!hasBluetoothPermission() || !btAdapter.isEnabled) return
        if (headsetProxy == null) {
            runCatching {
                btAdapter.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refresh(): HfpSnapshot {
        val btAdapter = adapter
        if (btAdapter == null || !hasBluetoothPermission() || !btAdapter.isEnabled) {
            val snap = HfpSnapshot(
                bluetoothEnabled = btAdapter?.isEnabled == true,
                proxyConnected = false,
                selectedDeviceConnected = false,
                otherConnectedCount = 0,
                bondedDevices = emptyList()
            )
            onSnapshotChanged(snap)
            return snap
        }

        connectProxyIfPossible()
        val proxy = headsetProxy
        val connectedDevices: List<BluetoothDevice> = runCatching {
            proxy?.connectedDevices ?: emptyList()
        }.getOrDefault(emptyList())
        val connectedAddrs = connectedDevices.map { it.address }.toSet()

        val bonded = runCatching {
            btAdapter.bondedDevices.orEmpty().map { dev ->
                val isConn = if (proxy != null) {
                    runCatching {
                        proxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED
                    }.getOrDefault(dev.address in connectedAddrs)
                } else {
                    dev.address in connectedAddrs
                }
                BondedHfpDevice(
                    address = dev.address,
                    displayName = dev.name?.takeIf { it.isNotBlank() } ?: "Bluetooth-устройство",
                    isHfpConnected = isConn
                )
            }.sortedWith(compareByDescending<BondedHfpDevice> { it.isHfpConnected }.thenBy { it.displayName })
        }.getOrDefault(emptyList())

        val selected = selectedAddress
        val selectedConnected = selected != null && bonded.any {
            it.address.equals(selected, ignoreCase = true) && it.isHfpConnected
        }
        val othersCount = connectedAddrs.count { addr ->
            selected == null || !addr.equals(selected, ignoreCase = true)
        }

        val snap = HfpSnapshot(
            bluetoothEnabled = true,
            proxyConnected = proxy != null,
            selectedDeviceConnected = selectedConnected,
            otherConnectedCount = othersCount,
            bondedDevices = bonded
        )
        onSnapshotChanged(snap)
        return snap
    }

    fun stop() {
        if (started) {
            started = false
            runCatching { context.unregisterReceiver(receiver) }
        }
        val proxy = headsetProxy
        if (proxy != null) {
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy) }
            headsetProxy = null
        }
    }
}
