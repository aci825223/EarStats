package com.earstats.app.data

import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.tracking.MediaTrackTracker
import org.junit.Assert.*
import org.junit.Test

class SessionContinuityAndDedupTest {
    private val left = "AA:00:00:00:00:11"
    private val right = "BB:00:00:00:00:22"

    private fun device(id: String, name: String, mac: String = "", type: DeviceType = DeviceType.TWS) =
        HeadphoneDevice(id, name, null, type, DeviceIconKey.BUDS_CASE, mac, 0, 1)

    @Test fun removesNestedSideAndProfileSuffixes() = with(DeviceIdentityResolver) {
        val suffixes = listOf("-L", "-R", "_L", "_R", " L", " R", "(L)", "(R)", "（L）", "（R）",
            " Left", " Right", "-Left", "-Right", " 左耳", " 右耳", "-LE", " LE", "_LE", "(LE)",
            " BLE", "-BLE", " Hands-Free", " AG Audio", " Stereo", " A2DP", " HFP", " Headset", " Audio")
        for (suffix in suffixes) {
            assertEquals(suffix, "HUAWEI FreeClip 2", normalizeBluetoothName("  HUAWEI\t FreeClip   2$suffix  "))
        }
        assertEquals("Buds", normalizeBluetoothName("Buds（r）-Le hands-FREE AG Audio Stereo"))
        assertEquals("Buds", normalizeBluetoothName("Buds-L Headset Audio"))
        assertEquals("X Audio", normalizeBluetoothName("X Audio"))
        assertEquals("X Headset", normalizeBluetoothName("X Headset"))
        assertEquals("Headset", normalizeBluetoothName("Headset"))
        assertEquals("MARSHALL", normalizeBluetoothName("MARSHALL"))
        assertEquals("", normalizeBluetoothName(null))
    }

    @Test fun canonicalIdsPreferRealNamesAndSeparateGenericDevicesByAddress() = with(DeviceIdentityResolver) {
        for (name in listOf(" ", "蓝牙耳机", "有线耳机", "Bluetooth", "HEADSET", "headphones", "earphones",
            "USB Audio", "usb-c", "audio device", "LE Audio", "unknown")) {
            assertTrue(name, isGenericDeviceName(name))
            assertEquals("bt:mac:$left", canonicalBluetoothId(normalizeBluetoothName(name), " " + left.lowercase() + " "))
            assertEquals("bt:generic", canonicalBluetoothId(name, " "))
        }
        assertEquals("bt:name:freeclip", canonicalBluetoothId(normalizeBluetoothName("FreeClip-L"), left))
        assertEquals("bt:name:freeclip", canonicalBluetoothId(normalizeBluetoothName("FREECLIP (R)"), right))
        assertEquals("bt:name:freeclip", canonicalBluetoothId(normalizeBluetoothName("FreeClip HFP"), null))
        assertEquals("audio:usb:generic", canonicalWiredId("USB Audio", true))
        assertEquals("audio:usb:dac", canonicalWiredId("DAC", true))
        assertEquals("audio:wired:generic", canonicalWiredId("有线耳机", false))
        assertEquals("audio:wired:earpods", canonicalWiredId("EarPods", false))
    }

    @Test fun macListRejectsNoiseAndDuplicatesAndIsBounded() = with(DeviceIdentityResolver) {
        assertFalse(isValidMac(null))
        assertFalse(isValidMac("AB:00:00:00:01"))
        assertFalse(isValidMac("ZZ:00:00:00:00:11"))
        assertTrue(isValidMac(left.lowercase()))
        assertEquals("$left,$right", mergeVendorMacs("noise," + left.lowercase() + ",$left", right))
        assertEquals(left, mergeVendorMacs(left, "not-a-mac"))
        assertEquals(setOf(left, right), extractMacs("$left,noise,$right,$left"))
        val info = (0..9).map { "AA:00:00:00:00:0$it" }.fold("", ::mergeVendorMacs)
        assertEquals(8, extractMacs(info).size)
        assertEquals(info, mergeVendorMacs(info, null))
    }

    @Test fun exactIdThenMacThenNameMatchAcrossLegacyIds() = with(DeviceIdentityResolver) {
        val incoming = device("bt:name:buds", "Buds-R", right)
        val byName = device("audio:bt:Buds-L", "Buds-L")
        val byMac = device("audio:bt:" + right.lowercase(), "Old name")
        val byHook = device("hook:vendor", "BUDS Hands-Free AG Audio", left)
        val exact = incoming.copy(originalName = "Different")
        assertSame(exact, findMatchingDevice(listOf(byName, byMac, exact), incoming))
        assertSame(byMac, findMatchingDevice(listOf(byName, byMac), incoming))
        assertSame(byName, findMatchingDevice(listOf(byName), incoming))
        assertSame(byHook, findMatchingDevice(listOf(byHook), incoming))
        assertSame(byHook, findMatchingDevice(listOf(byHook), device("bt:mac:$left", "蓝牙耳机")))
        assertEquals("$right,$left", combinedMacs(byMac, byHook))
    }

    @Test fun neverMatchDemoOrUnrelatedGenericAndWiredNames() = with(DeviceIdentityResolver) {
        val incoming = device("bt:name:buds", "Buds")
        assertNull(findMatchingDevice(listOf(incoming.copy(isDemo = true)), incoming))
        assertNull(findMatchingDevice(listOf(incoming), incoming.copy(isDemo = true)))
        assertNull(findMatchingDevice(listOf(device("audio:usb:buds", "Buds", type = DeviceType.WIRED)), incoming))
        assertNull(findMatchingDevice(listOf(device("audio:bt:$left", "蓝牙耳机")), device("bt:mac:$right", "蓝牙耳机")))
    }

    @Test fun routesAndIcons() = with(DeviceIdentityResolver) {
        assertEquals((1..7).toList(), listOf(8, 26, 7, 22, 3, 4, 11).map(::routePriority))
        assertEquals(99, routePriority(2))
        fun bluetooth(name: String) = inferDeviceTypeAndIcon(name, isBluetooth = true, isUsb = false)
        for (name in listOf("FreeClip 2", "耳夹", "OpenFit", "Ultra Open")) {
            assertEquals(DeviceType.TWS to DeviceIconKey.OPEN_EAR_CLIP, bluetooth(name))
        }
        for (name in listOf("WH-1000XM5", "AirPods Max", "QC45", "头戴")) {
            assertEquals(DeviceType.OVER_EAR to DeviceIconKey.OVER_EAR, bluetooth(name))
        }
        assertEquals(DeviceType.NECKBAND to DeviceIconKey.NECKBAND, bluetooth("FreeLace"))
        assertEquals(DeviceType.TWS to DeviceIconKey.AIRPODS_PRO, bluetooth("AirPods Pro"))
        assertEquals(DeviceType.TWS to DeviceIconKey.BUDS_CASE, bluetooth("Buds"))
        assertEquals(DeviceType.WIRED to DeviceIconKey.USB_C, inferDeviceTypeAndIcon("DAC", false, true))
        assertEquals(DeviceType.WIRED to DeviceIconKey.EARPODS, inferDeviceTypeAndIcon("EarPods", false, true))
        assertEquals(DeviceType.WIRED to DeviceIconKey.EARPODS, inferDeviceTypeAndIcon("Wired", false, false))
    }

    @Test fun resumeUsesOriginalRowAndBoundedGap() {
        val row = WearSession(7, "buds", 100, 500, 400, 30f, 60f, "test")
        fun resume(gap: Long, clean: Boolean = false, id: String = "buds") =
            SessionContinuity.resumeWear(row, 500 + gap, id, clean)
        assertEquals(row.copy(endTime = 1_800_500L, durationMs = 1_800_400L), resume(1_800_000))
        assertNull(resume(1_800_001))
        assertNull(resume(180_001, id = "other"))
        assertNull(resume(180_001, clean = true))
        assertEquals(7L, resume(180_000, clean = true)?.id)
        assertEquals(row, resume(0))
        assertNull(resume(-1))
        assertNull(SessionContinuity.resumeWear(row, 500 + 60_000L, "buds", clean = true, latestOverallDeviceId = "other"))
        assertNull(SessionContinuity.resumeWear(null, 500, "buds", false))
    }

    @Test fun mediaTrackerDeduplicatesTimestampAndHonorsPausedController() {
        MediaTrackTracker.clearNotificationSources(notify = false)
        MediaTrackTracker.updateFromXposed(null)
        var changes = 0
        MediaTrackTracker.onTrackChanged = { changes++ }
        try {
            val t1 = NowPlayingTrack("晴天", "周杰伦", "叶惠美", "com.netease.cloudmusic", "网易云音乐", true, 1000L)
            val t2 = t1.copy(updatedAt = 9999L)
            MediaTrackTracker.updateFromNotificationListener(t1, notify = true)
            assertEquals(1, changes)
            // Polling with a newer updatedAt for the exact same song must NOT trigger another change
            MediaTrackTracker.updateFromNotificationListener(t2, notify = true)
            assertEquals(1, changes)

            // Fallback notification is suppressed when controller explicitly reports that package paused
            MediaTrackTracker.updateFromNotificationFallback(t1)
            MediaTrackTracker.updateFromNotificationListener(null, pausedPkgs = setOf("com.netease.cloudmusic"), notify = false)
            assertNull(MediaTrackTracker.effectiveTrack(audioActive = true))

            // Fallback notification is also suppressed when audio is inactive
            MediaTrackTracker.updateFromNotificationListener(null, pausedPkgs = emptySet(), notify = false)
            assertEquals("晴天", MediaTrackTracker.effectiveTrack(audioActive = true)?.title)
            assertNull(MediaTrackTracker.effectiveTrack(audioActive = false))
        } finally {
            MediaTrackTracker.onTrackChanged = null
            MediaTrackTracker.clearNotificationSources(notify = false)
            MediaTrackTracker.updateFromXposed(null)
        }
    }

    @Test fun musicRequiresSamePlayerAndRecentCheckpoint() {
        val row = MusicSession(8, "buds", 7, "player", "music", 100, 500, 400, 30f, 60f, "test")
        assertEquals(row.copy(endTime = 90_500, durationMs = 90_400), SessionContinuity.resumeMusic(row, 90_500, "player"))
        assertNull(SessionContinuity.resumeMusic(row, 90_501, "player"))
        assertNull(SessionContinuity.resumeMusic(row, 499, "player"))
        assertNull(SessionContinuity.resumeMusic(row, 500, "other"))
    }

    @Test fun compactionWeightsOnlySampledTimeAndPreservesLongestEnd() {
        val group = SessionGroup(1, "a", 0, 100, 100, 10f, 50f, null)
        assertTrue(group.merge(SessionGroup(2, "a", 120100, 120400, 300, 30f, 70f, null), 120000))
        assertEquals(25f, group.volume, .001f)
        assertEquals(65f, group.db, .001f)
        assertTrue(group.merge(SessionGroup(3, "a", 120200, 120300, 100, 50f, 90f, null), 120000))
        assertEquals(30f, group.volume, .001f)
        assertEquals(70f, group.db, .001f)
        assertEquals(120400L, group.end)
        assertEquals(listOf(2L, 3L), group.duplicates)
        assertFalse(group.merge(SessionGroup(4, "a", 240401, 240500, 99, 0f, 0f, null), 120000))
        assertFalse(group.merge(SessionGroup(5, "b", 120400, 120500, 100, 0f, 0f, null), 120000))
        assertFalse(group.merge(SessionGroup(6, "a", 120400, 120500, 100, 0f, 0f, "other"), 60000))
    }

    @Test fun normalizesRollingLyricMetadataFromChinesePlayers() {
        assertEquals(
            "天龙八部之宿敌" to "许嵩",
            EarStatsMediaListenerService.normalizeTrackMetadata(
                "月下门童喟叹 昨夜太平长安",
                "天龙八部之宿敌 — 许嵩",
                "天龙八部之宿敌"
            )
        )
        assertEquals(
            "晴天" to "周杰伦",
            EarStatsMediaListenerService.normalizeTrackMetadata("晴天", "周杰伦", "叶惠美")
        )
        assertEquals(
            "晴天" to "周杰伦",
            EarStatsMediaListenerService.normalizeTrackMetadata("晴天 - 周杰伦", "", "")
        )
    }
}
