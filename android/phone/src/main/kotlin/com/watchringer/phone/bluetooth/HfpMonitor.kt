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
    val connectedAddresses: Set<String> = emptySet(),
    val untrustedConnectedCount: Int = 0,
    val bondedDevices: List<BondedHfpDevice> = emptyList()
)

/**
 * Monitors public BluetoothProfile.HEADSET (HFP) state across all bound trusted watches.
 * Never exports raw MAC addresses to logs.
 */
class HfpMonitor(private val context: Context, private val onSnapshotChanged: (HfpSnapshot) -> Unit) {
    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    @Volatile
    private var boundAddressesUpper: Set<String> = emptySet()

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

    fun start(boundHfpAddresses: Set<String>) {
        boundAddressesUpper = boundHfpAddresses.filter { it.isNotBlank() }.map { it.uppercase() }.toSet()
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

    fun updateBoundAddresses(addresses: Set<String>) {
        boundAddressesUpper = addresses.filter { it.isNotBlank() }.map { it.uppercase() }.toSet()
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
                connectedAddresses = emptySet(),
                untrustedConnectedCount = 0,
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
        val connectedUpper = connectedDevices.map { it.address.uppercase() }.toSet()

        val bonded = runCatching {
            btAdapter.bondedDevices.orEmpty().map { dev ->
                val addrUpper = dev.address.uppercase()
                val isConn = if (proxy != null) {
                    runCatching {
                        proxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED
                    }.getOrDefault(addrUpper in connectedUpper)
                } else {
                    addrUpper in connectedUpper
                }
                BondedHfpDevice(
                    address = dev.address,
                    displayName = dev.name?.takeIf { it.isNotBlank() } ?: "Bluetooth-устройство",
                    isHfpConnected = isConn
                )
            }.sortedWith(compareByDescending<BondedHfpDevice> { it.isHfpConnected }.thenBy { it.displayName })
        }.getOrDefault(emptyList())

        val allConnectedUpper = (connectedUpper + bonded.filter { it.isHfpConnected }.map { it.address.uppercase() })
        val trustedBound = boundAddressesUpper
        val untrustedCount = allConnectedUpper.count { it !in trustedBound }

        val snap = HfpSnapshot(
            bluetoothEnabled = true,
            proxyConnected = proxy != null,
            connectedAddresses = allConnectedUpper,
            untrustedConnectedCount = untrustedCount,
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
