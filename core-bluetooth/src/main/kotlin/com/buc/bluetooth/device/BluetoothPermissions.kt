package com.buc.bluetooth.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Runtime permission policy for Bluetooth (spec §2.1 / §15.4).
 *
 * Android 12+ splits Bluetooth access into SCAN/CONNECT; before that, device discovery
 * requires location permission. The app never asks for location on Android 12+ because
 * BLUETOOTH_SCAN is declared with `neverForLocation`.
 */
object BluetoothPermissions {

    val bluetoothScan: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Manifest.permission.BLUETOOTH_SCAN
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }

    val bluetoothConnect: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Manifest.permission.BLUETOOTH_CONNECT
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }

    /** Permissions that must be requested at runtime for the given action. */
    fun requiredForScanning(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun requiredForConnecting(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun missingForScanning(context: Context): List<String> = requiredForScanning().filterNot {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun missingForConnecting(context: Context): List<String> = requiredForConnecting().filterNot {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun hasScanPermissions(context: Context): Boolean = missingForScanning(context).isEmpty()

    fun hasConnectPermissions(context: Context): Boolean = missingForConnecting(context).isEmpty()
}
