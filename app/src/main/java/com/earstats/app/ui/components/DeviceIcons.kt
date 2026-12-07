package com.earstats.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.ui.theme.LocalEarStatsColors

@Composable fun DeviceIcon(iconKey: DeviceIconKey, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current
    Canvas(modifier.size(64.dp)) {
        val s=size.minDimension/64f
        translate(center.x-32*s,center.y-32*s) { scale(s,s,Offset.Zero) {
            fun block(x:Float,y:Float,w:Float,h:Float,r:Float,color:Color=c.wearAccent) = drawRoundRect(color,Offset(x,y),Size(w,h),CornerRadius(r,r))
            fun line(x:Float,y:Float,u:Float,v:Float,color:Color=c.cardSurface,width:Float=1.5f) = drawLine(color,Offset(x,y),Offset(u,v),width,StrokeCap.Round)
            when(iconKey){
                DeviceIconKey.BUDS_CASE -> { block(7f,17f,50f,34f,12f);line(8f,30f,56f,30f);drawCircle(c.cardSurface,1.4f,Offset(32f,37f)) }
                DeviceIconKey.OVER_EAR -> { drawArc(c.wearAccent,180f,180f,false,Offset(11f,8f),Size(42f,46f),style=Stroke(4f)); block(9f,29f,12f,23f,5f);block(43f,29f,12f,23f,5f);line(17f,33f,17f,47f);line(47f,33f,47f,47f) }
                DeviceIconKey.USB_C -> { block(23f,9f,18f,15f,3f);block(20f,21f,24f,24f,6f);line(32f,44f,32f,59f,c.wearAccent,4f);line(26f,14f,38f,14f);line(24f,24f,40f,24f) }
                DeviceIconKey.AIRPODS_PRO,DeviceIconKey.EARPODS -> for(i in 0..1){ val x=if(i==0)20f else 44f; val pro=iconKey==DeviceIconKey.AIRPODS_PRO
                    rotate(if(i==0)12f else -12f,Offset(x,30f)) { block(x-3f,23f,6f,if(pro)21f else 25f,3f);block(x-8f,14f,16f,16f,7f);block(x-5f,17f,8f,3f,1.5f,c.cardSurface)
                        if(pro) block(if(i==0)x+4 else x-12,21f,8f,7f,3f) else line(x,47f,x,59f,c.wearAccent,1.6f)
                    }
                }
            }
        } }
    }
}
