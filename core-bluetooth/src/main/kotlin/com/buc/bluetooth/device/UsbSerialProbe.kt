package com.buc.bluetooth.device

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * USB OTG serial discovery and permission handling (U2, roadmap §U2).
 *
 * Discovery is now driver based: the library prober recognises CH340/CP210x/FTDI/PL2303/CDC-ACM
 * adapters, and [UsbSerialCatalog] supplies friendly labels plus a CDC fallback for boards the
 * prober does not know. Permission requests are bound to one device (+ port) and coalesced so a
 * double tap cannot leave a receiver dangling.
 */
object UsbSerialProbe {

    const val ACTION_USB_PERMISSION = "com.buc.bluetooth.USB_PERMISSION"

    private const val CLASS_COMM = 0x02
    private const val CLASS_CDC_DATA = 0x0A

    private val lock = Any()
    private var requestSeq = 1
    private val pendingCallbacks = ConcurrentHashMap<String, MutableList<(Boolean) -> Unit>>()

    fun manager(context: Context): UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    /**
     * Every attached USB device that either the prober or the CDC fallback can drive.
     * Unsupported devices are returned too (with `driverName == null`) so the UI can explain why
     * a device cannot be opened instead of silently hiding it.
     */
    fun listDevices(context: Context): List<UsbSerialDeviceInfo> {
        val usb = manager(context) ?: return emptyList()
        val prober = UsbSerialProber.getDefaultProber()
        return usb.deviceList.values
            .map { probe(it, prober) }
            .sortedWith(
                compareByDescending<UsbSerialDeviceInfo> { it.supported }
                    .thenByDescending { it.manufacturer != null }
                    .thenBy { it.title },
            )
    }

    /** Re-emits the device list whenever an adapter is attached or detached (roadmap §U2). */
    fun observe(context: Context): Flow<List<UsbSerialDeviceInfo>> = callbackFlow {
        val appContext = context.applicationContext
        trySend(listDevices(appContext))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED,
                    UsbManager.ACTION_USB_DEVICE_DETACHED,
                    -> trySend(listDevices(appContext))
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        register(appContext, receiver, filter)
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }

    /** Kept for the legacy CDC-only list; prefer [listDevices]. */
    fun listCdcDevices(context: Context): List<UsbDevice> =
        manager(context)?.deviceList?.values?.filter { isCdc(it) }.orEmpty()

    fun isCdc(device: UsbDevice): Boolean {
        if (device.deviceClass == CLASS_COMM || device.deviceClass == CLASS_CDC_DATA) return true
        for (index in 0 until device.interfaceCount) {
            val ifaceClass = device.getInterface(index).interfaceClass
            if (ifaceClass == CLASS_COMM || ifaceClass == CLASS_CDC_DATA) return true
        }
        return false
    }

    /** True when the device is a bulk-only bridge we know how to drive (not just any USB device). */
    fun isSupported(device: UsbDevice): Boolean {
        val info = probe(device, UsbSerialProber.getDefaultProber())
        return info.supported
    }

    fun hasPermission(context: Context, device: UsbDevice): Boolean =
        manager(context)?.hasPermission(device) == true

    /** Live [UsbDevice] for a device name (permission prompts need the platform object). */
    fun deviceByName(context: Context, deviceName: String): UsbDevice? =
        manager(context)?.deviceList?.values?.firstOrNull { it.deviceName == deviceName }

    fun displayName(device: UsbDevice): String {
        val name = device.productName?.takeIf { it.isNotBlank() }
            ?: device.manufacturerName?.takeIf { it.isNotBlank() }
        return name ?: "USB %04X:%04X".format(device.vendorId, device.productId)
    }

    /**
     * Requests access for one device and reports the grant through [onResult].
     *
     * Repeated taps for the same device are coalesced: the second caller joins the pending
     * request instead of registering a second receiver (roadmap §U2).
     */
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
        synchronized(lock) {
            val existing = pendingCallbacks[device.deviceName]
            if (existing != null) {
                existing.add(onResult)
                return
            }
            pendingCallbacks[device.deviceName] = mutableListOf(onResult)
        }

        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                runCatching { appContext.unregisterReceiver(this) }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val grantedDevice = IntentCompat.getParcelableExtra(
                    intent,
                    UsbManager.EXTRA_DEVICE,
                    UsbDevice::class.java,
                )
                val key = grantedDevice?.deviceName ?: device.deviceName
                val callbacks = synchronized(lock) {
                    pendingCallbacks.remove(key) ?: pendingCallbacks.remove(device.deviceName)
                }
                callbacks?.toList()?.forEach { it(granted) }
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        register(appContext, receiver, filter)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
        val requestCode = synchronized(lock) { requestSeq++ }
        val pending = PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
        runCatching { usb.requestPermission(device, pending) }.onFailure {
            runCatching { appContext.unregisterReceiver(receiver) }
            val callbacks = synchronized(lock) { pendingCallbacks.remove(device.deviceName) }
            callbacks?.toList()?.forEach { it(false) }
        }
    }

    private fun probe(device: UsbDevice, prober: UsbSerialProber): UsbSerialDeviceInfo {
        val driver = runCatching { prober.probeDevice(device) }.getOrNull()
        val driverName = UsbSerialCatalog.driverLabelFromClassName(driver?.javaClass?.simpleName)
            ?: UsbSerialCatalog.fallbackDriver(
                device.vendorId,
                device.productId,
                isCdc(device),
            )
        val portCount = runCatching { driver?.ports?.size ?: 0 }.getOrDefault(0)
        return UsbSerialDeviceInfo(
            deviceName = device.deviceName,
            vendorId = device.vendorId,
            productId = device.productId,
            manufacturer = device.manufacturerName?.takeIf { it.isNotBlank() },
            product = device.productName?.takeIf { it.isNotBlank() },
            driverName = driverName,
            portCount = portCount.coerceAtLeast(1),
        )
    }

    private fun register(context: Context, receiver: BroadcastReceiver, filter: IntentFilter) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }
}
