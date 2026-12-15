package com.earstats.app.data

import java.util.Locale

object DeviceIdentityResolver {
    private val spaces = Regex("""[\s\p{Zs}]+""")
    private val suffix = Regex(
        """(?:[-_ ](?:L|R|LE|BLE|Left|Right|左耳|右耳)|[（(](?:L|R|LE)[）)]| (?:Hands-Free|AG Audio|Stereo|A2DP|HFP))$""",
        RegexOption.IGNORE_CASE
    )
    private val audioSuffix = Regex(" (?:Headset|Audio)$", RegexOption.IGNORE_CASE)
    private val genericNames = setOf(
        "蓝牙耳机", "有线耳机", "耳机", "bluetooth", "bluetooth headset", "bluetooth headphones",
        "headset", "headphones", "earphones", "usb audio", "usb", "usb-c", "audio device",
        "le audio", "le", "unknown"
    )
    private val mac = Regex("""(?i)(?:[0-9a-f]{2}:){5}[0-9a-f]{2}""")
    private val clip = Regex("freeclip|耳夹|clip|openfit|ultra open")
    private val overEar = Regex("wh-|max|xm[456]|studio|qc|momentum|headphone|头戴")
    private val neckband = Regex("freelace|wi-|neck|颈挂")

    fun normalizeBluetoothName(rawName: String?): String {
        var name = rawName.orEmpty().trim().replace(spaces, " ")
        while (true) {
            val tail = suffix.find(name) ?: audioSuffix.find(name)?.takeIf { it.range.first >= 2 }
                ?: return name
            name = name.substring(0, tail.range.first).trimEnd()
        }
    }

    fun isGenericDeviceName(name: String): Boolean =
        name.isBlank() || name.trim().lowercase(Locale.ROOT) in genericNames

    fun canonicalBluetoothId(normalizedName: String, rawAddress: String?): String = when {
        !isGenericDeviceName(normalizedName) -> "bt:name:" + normalizedName.lowercase(Locale.ROOT)
        !rawAddress.isNullOrBlank() -> "bt:mac:" + rawAddress.trim().uppercase(Locale.ROOT)
        else -> "bt:generic"
    }

    fun canonicalWiredId(normalizedName: String, isUsb: Boolean): String {
        val kind = if (isUsb) "usb" else "wired"
        val name = if (isGenericDeviceName(normalizedName)) "generic" else normalizedName.lowercase(Locale.ROOT)
        return "audio:$kind:$name"
    }

    fun routePriority(audioDeviceType: Int): Int = when (audioDeviceType) {
        8 -> 1 // A2DP
        26 -> 2 // BLE headset
        7 -> 3 // SCO
        22 -> 4 // USB headset
        3 -> 5 // Wired headset
        4 -> 6 // Wired headphones
        11 -> 7 // USB device
        else -> 99
    }

    fun inferDeviceTypeAndIcon(name: String, isBluetooth: Boolean, isUsb: Boolean): Pair<DeviceType, DeviceIconKey> {
        val key = name.lowercase(Locale.ROOT)
        return when {
            !isBluetooth && isUsb && "earpods" !in key -> DeviceType.WIRED to DeviceIconKey.USB_C
            !isBluetooth -> DeviceType.WIRED to DeviceIconKey.EARPODS
            clip.containsMatchIn(key) -> DeviceType.TWS to DeviceIconKey.OPEN_EAR_CLIP
            overEar.containsMatchIn(key) -> DeviceType.OVER_EAR to DeviceIconKey.OVER_EAR
            neckband.containsMatchIn(key) -> DeviceType.NECKBAND to DeviceIconKey.NECKBAND
            "airpods" in key -> DeviceType.TWS to DeviceIconKey.AIRPODS_PRO
            else -> DeviceType.TWS to DeviceIconKey.BUDS_CASE
        }
    }

    fun isValidMac(s: String?): Boolean = s != null && mac.matches(s.trim())

    fun extractMacs(vendorInfo: String): Set<String> = vendorInfo.splitToSequence(',', ';', ' ', '\n', '\t')
        .map { it.trim() }.filter(::isValidMac).map { it.uppercase(Locale.ROOT) }.toCollection(linkedSetOf())

    fun mergeVendorMacs(existingVendorInfo: String, newMac: String?): String {
        val addresses = extractMacs(existingVendorInfo).toMutableSet()
        if (newMac != null && isValidMac(newMac)) addresses.add(newMac.trim().uppercase(Locale.ROOT))
        return addresses.take(8).joinToString(",")
    }

    private fun addresses(device: HeadphoneDevice): Set<String> {
        val id = device.deviceId
        val address = when {
            id.startsWith("audio:bt:") -> id.removePrefix("audio:bt:")
            id.startsWith("bt:mac:") -> id.removePrefix("bt:mac:")
            id.startsWith("hook:") -> id.removePrefix("hook:")
            else -> null
        }
        val known = extractMacs(device.vendorInfo)
        return if (address != null && isValidMac(address)) known + address.trim().uppercase(Locale.ROOT) else known
    }

    internal fun combinedMacs(primary: HeadphoneDevice, other: HeadphoneDevice): String =
        (addresses(primary) + addresses(other)).take(8).joinToString(",")

    fun findMatchingDevice(existing: List<HeadphoneDevice>, incoming: HeadphoneDevice): HeadphoneDevice? {
        if (incoming.isDemo) return null
        val candidates = existing.asSequence().filterNot { it.isDemo }
        candidates.firstOrNull { it.deviceId == incoming.deviceId }?.let { return it }
        val incomingMacs = addresses(incoming)
        if (incomingMacs.isNotEmpty()) {
            candidates.firstOrNull { addresses(it).any(incomingMacs::contains) }?.let { return it }
        }
        val name = normalizeBluetoothName(incoming.originalName)
        if (isGenericDeviceName(name)) return null
        return candidates.firstOrNull {
            (it.deviceType == DeviceType.WIRED) == (incoming.deviceType == DeviceType.WIRED) &&
                normalizeBluetoothName(it.originalName).equals(name, ignoreCase = true)
        }
    }
}
