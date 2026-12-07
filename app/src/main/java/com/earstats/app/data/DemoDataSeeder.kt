package com.earstats.app.data

import java.time.*
import kotlin.random.Random

object DemoDataSeeder {
    fun seedIfNeeded(db:EarStatsDatabaseHelper, now:Long=System.currentTimeMillis()) = db.transaction {
        if(db.hasDemo()) return@transaction
        val zone=ZoneId.systemDefault(); val rng=Random(20250101)
        var day=LocalDate.of(2025,1,1);val last=minOf(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), LocalDate.of(2026,12,31))
        val devices=mutableMapOf<Int,HeadphoneDevice>(); val names=listOf("OPPO Enco Free4","AirPods Pro 3","EarPods")
        val apps=listOf("com.netease.cloudmusic","com.apple.android.music","com.tencent.qqmusic","com.spotify.music")
        while(day<=last) {
            val skip=rng.nextInt(12)==0 && day!=last
            for(hour in listOf(7,12,18)) {
                if(skip || (hour!=7 && rng.nextInt(3)==0)) continue
                val start=java.time.ZonedDateTime.of(day,LocalTime.of(hour+rng.nextInt(2),rng.nextInt(60)),zone).toInstant().toEpochMilli()
                val end=minOf(now,start+rng.nextInt(23,123)*60000L);if(end-start<60000) continue
                val i=when(rng.nextInt(10)){ in 0..4 -> 0; in 5..7 -> 1;else -> 2 };val id="demo:$i"
                val device=devices[i]?.copy(lastSeenAt=end) ?: HeadphoneDevice(id,names[i],null,if(i==2)DeviceType.WIRED else DeviceType.TWS,listOf(DeviceIconKey.BUDS_CASE,DeviceIconKey.AIRPODS_PRO,DeviceIconKey.EARPODS)[i],if(i==0) "OPPO" else "Apple",start,end,true)
                devices[i]=device;db.saveDevice(device)
                val volume=rng.nextInt(35,61).toFloat();val level=45f+.55f*volume
                val wear=db.saveWear(WearSession(0,id,start,end,end-start,volume,level,"demo",true));val ms=(end-start)*rng.nextInt(55,76)/100;val begin=start+(end-start-ms)/2
                db.saveMusic(MusicSession(0,id,wear,apps.random(rng),"music",begin,begin+ms,ms,volume,level,"demo",true))
            };day=day.plusDays(1)
        }
    }
}
