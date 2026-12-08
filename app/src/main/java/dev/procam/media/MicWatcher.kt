package dev.procam.media


import dev.procam.tx
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Watches for external microphones (USB, wired headset / 3.5 mm, Bluetooth) being plugged in or removed. */
class MicWatcher(ctx: Context, private val onChange: (List<AudioDeviceInfo>) -> Unit) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = update()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = update()
    }

    fun start() {
        try { am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) } catch (_: Throwable) {}
        update()
    }

    fun stop() { try { am.unregisterAudioDeviceCallback(callback) } catch (_: Throwable) {} }

    private fun update() {
        val list = try { am.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.isSource && isExternal(it.type) } } catch (_: Throwable) { emptyList() }
        onChange(list.sortedBy { rank(it.type) })
    }

    companion object {
        private val WIRED = setOf(
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_DOCK,
        )
        private val WIRELESS = setOf(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO)

        fun isExternal(type: Int) = type in WIRED || type in WIRELESS
        fun isBluetooth(type: Int) = type in WIRELESS
        /** USB and wired first (full quality), Bluetooth last (headset profile: 16 kHz mono). */
        fun rank(type: Int) = when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> 0
            AudioDeviceInfo.TYPE_USB_HEADSET -> 1
            AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_LINE_ANALOG -> 2
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_DOCK -> 3
            AudioDeviceInfo.TYPE_BLE_HEADSET -> 4
            else -> 5
        }

        fun kind(type: Int) = when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> tx("유선 이어폰")
            AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL -> tx("라인 입력")
            AudioDeviceInfo.TYPE_DOCK -> tx("도크")
            AudioDeviceInfo.TYPE_BLE_HEADSET -> tx("블루투스 LE")
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> tx("블루투스")
            else -> tx("외부")
        }

        fun describe(d: AudioDeviceInfo): String {
            val name = d.productName?.toString()?.trim().orEmpty()
            val k = kind(d.type)
            return if (name.isEmpty() || name.equals(android.os.Build.MODEL, true)) k else "$name ($k)"
        }
    }
}
