package com.buc.bluetooth.device

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Minimal USB OTG serial discovery for CDC-ACM devices (M3 §21 item 5).
 *
 * Android has no public serial API, so we talk to the CDC-ACM function directly through
 * [UsbManager] instead of pulling in a third-party library (spec §2.2 prefers official API).
 */
object UsbSerialProbe {

    const val ACTION_USB_PERMISSION = "com.buc.bluetooth.USB_PERMISSION"

    private const val CLASS_COMM = 0x02
    private const val CLASS_CDC_DATA = 0x0A

    fun manager(context: Context): UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    /** Devices that expose a CDC communication interface or data interface. */
    fun listCdcDevices(context: Context): List<UsbDevice> {
        val usb = manager(context) ?: return emptyList()
        return usb.deviceList.values.filter { device -> isCdc(device) }
    }

    fun isCdc(device: UsbDevice): Boolean {
        if (device.deviceClass == CLASS_COMM || device.deviceClass == CLASS_CDC_DATA) return true
        for (index in 0 until device.interfaceCount) {
            val ifaceClass = device.getInterface(index).interfaceClass
            if (ifaceClass == CLASS_COMM || ifaceClass == CLASS_CDC_DATA) return true
        }
        return false
    }

    fun hasPermission(context: Context, device: UsbDevice): Boolean =
        manager(context)?.hasPermission(device) == true

    fun displayName(device: UsbDevice): String {
        val name = device.productName?.takeIf { it.isNotBlank() }
            ?: device.manufacturerName?.takeIf { it.isNotBlank() }
        return name ?: "USB ${device.vendorId.toString(16)}:${device.productId.toString(16)}"
    }

    /** Requests permission and reports the result through [onResult]; the receiver unregisters itself. */
    fun requestPermission(context: Context, device: UsbDevice, onResult: (Boolean) -> Unit) {
        val usb = manager(context)
        if (usb == null) {
            onResult(false)
            return
        }
        if (usb.hasPermission(device)) {
            onResult(true)
            return
        }
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                runCatching { appContext.unregisterReceiver(this) }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                onResult(granted)
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
        val pending = PendingIntent.getBroadcast(appContext, 0, intent, flags)
        usb.requestPermission(device, pending)
    }
}
