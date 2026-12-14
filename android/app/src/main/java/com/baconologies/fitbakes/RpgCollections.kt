package com.baconologies.fitbakes

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private val cyan=Color(0xFF83E9FF)
private val violet=Color(0xFFB5A0FF)
private val gold=Color(0xFFFFD48B)
private val muted=Color(0xFFA8B6D0)

@Composable internal fun BossEmblem(rank:String,available:Boolean){
    val tone=if(available)violet else muted
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Canvas(Modifier.size(58.dp)){
            val c=Offset(size.width/2,size.height/2);val r=size.width*.44f
            val p=Path().apply{moveTo(c.x,c.y-r);lineTo(c.x+r*.86f,c.y-r*.5f);lineTo(c.x+r*.86f,c.y+r*.5f);lineTo(c.x,c.y+r);lineTo(c.x-r*.86f,c.y+r*.5f);lineTo(c.x-r*.86f,c.y-r*.5f);close()}
            drawPath(p,tone.copy(alpha=.13f));drawPath(p,tone,style=Stroke(2f))
            val mask=Path().apply{moveTo(c.x-r*.55f,c.y-r*.38f);lineTo(c.x,c.y-r*.15f);lineTo(c.x+r*.55f,c.y-r*.38f);lineTo(c.x+r*.32f,c.y+r*.28f);lineTo(c.x,c.y+r*.57f);lineTo(c.x-r*.32f,c.y+r*.28f);close()}
            drawPath(mask,tone,style=Stroke(2f));drawLine(tone,Offset(c.x-r*.37f,c.y),Offset(c.x-r*.1f,c.y+r*.08f),3f);drawLine(tone,Offset(c.x+r*.1f,c.y+r*.08f),Offset(c.x+r*.37f,c.y),3f)
        }
        Column{Text("RANK "+rank.ifBlank{"—"},color=tone,fontWeight=FontWeight.Bold,fontSize=19.sp);Text(if(available)"Challenge available" else "Locked",color=muted,fontSize=12.sp)}
    }
}

@Composable internal fun SkillCollection(skills:List<JSONObject>,motion:Boolean,enabled:Boolean,unlock:(Int)->Unit){
    var filter by rememberSaveable{mutableStateOf("All")}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("SKILL MATRIX",color=violet,fontSize=12.sp,letterSpacing=2.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("All","Ready","Learned").forEach{value->FilterChip(filter==value,{filter=value},label={Text(value)},modifier=Modifier.weight(1f))}}
        val shown=skills.filter{skill->when(filter){"Ready"->skill.optInt("level")==0&&skill.obj("requirement").optBoolean("eligible");"Learned"->skill.optInt("level")>0;else->true}}
        if(shown.isEmpty())Text("No skills in this view.",color=muted)
        shown.forEach{skill->key(skill.optInt("id")){
            val level=skill.optInt("level");val max=skill.optInt("maxLevel");val ready=level==0&&skill.obj("requirement").optBoolean("eligible")
            val tone=if(level>0)cyan else if(ready)gold else muted
            SystemPanel(tone){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Box(Modifier.size(44.dp).border(1.dp,tone,androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(tone.copy(alpha=.12f),CutCornerShape(9.dp)),contentAlignment=Alignment.Center){Text(if(level>0)"✦" else "◇",color=tone,fontSize=24.sp)}
                    Column(Modifier.weight(1f)){Text(skill.clean("name"),fontSize=18.sp,fontWeight=FontWeight.Bold);Text(if(level>0)"LEARNED · LV $level" else if(ready)"READY TO UNLOCK" else "LOCKED",fontSize=10.sp,color=tone,letterSpacing=1.sp)}
                }
                if(skill.clean("description").isNotBlank())Text(skill.clean("description"),fontSize=13.sp,color=muted)
                val req=skill.obj("requirement")
                val hint=listOf("description","label","hint","message").firstNotNullOfOrNull{req.clean(it).takeIf{v->v.isNotBlank()}}
                if(level==0&&!ready&&hint!=null)Text(hint,fontSize=12.sp,color=muted)
                if(max>0){
                    val progress=animateFloatAsState(progressFraction(level,max),if(motion)tween(SystemMotion.ProgressMs,easing=SystemMotion.Out)else snap(),label="skill level")
                    Text("Level $level / $max",fontSize=12.sp,color=tone)
                    GlassProgress({progress.value},Modifier.fillMaxWidth().height(5.dp),tone)
                }
                if(ready)SystemAction("Unlock skill",{unlock(skill.optInt("id"))},Modifier.fillMaxWidth(),enabled,gold,motion)
            }
        }}
    }
}

@Composable internal fun InventoryCollection(items:List<JSONObject>,motion:Boolean,enabled:Boolean,equip:(Int,Boolean)->Unit){
    var filter by rememberSaveable{mutableStateOf("All")}
    var selected by rememberSaveable{mutableIntStateOf(0)}
    val shown=items.filter{when(filter){"Equipped"->it.optBoolean("equipped");"Equipment"->it.optBoolean("equippable");else->true}}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        SystemPanel{
            Text("LOADOUT",color=cyan,fontSize=11.sp,letterSpacing=2.sp)
            Text(items.count{it.optBoolean("equipped")}.toString()+" equipped · "+items.size+" item types",fontSize=19.sp,fontWeight=FontWeight.Bold)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("All","Equipped","Equipment").forEach{v->FilterChip(filter==v,{filter=v},label={Text(v,fontSize=11.sp)},modifier=Modifier.weight(1f))}}
        if(shown.isEmpty())Text("No items in this view.",color=muted)
        shown.chunked(2).forEach{pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            pair.forEach{item->
                val tone=rarityTone(item.clean("rarity"))
                val shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                Column(Modifier.weight(1f).clip(shape).systemFrame(tone).clickable(role=androidx.compose.ui.semantics.Role.Button){selected=item.optInt("id")}.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Box(Modifier.fillMaxWidth().height(54.dp).background(tone.copy(alpha=.10f),shape),contentAlignment=Alignment.Center){Text(if(item.optBoolean("equippable"))"◇" else "▣",fontSize=32.sp,color=tone)}
                    Text(item.clean("rarity").uppercase().ifBlank{"ITEM"},color=tone,fontSize=10.sp,fontWeight=FontWeight.Bold)
                    Text(item.clean("name"),fontWeight=FontWeight.Bold,fontSize=15.sp)
                    Text("×"+item.optInt("quantity"),color=muted,fontSize=12.sp)
                    Text(if(item.optBoolean("equipped"))"EQUIPPED" else "View details",color=if(item.optBoolean("equipped"))cyan else muted,fontSize=11.sp)
                }
            }
            if(pair.size==1)Spacer(Modifier.weight(1f))
        }}
    }
    val item=items.firstOrNull{it.optInt("id")==selected}
    if(item!=null)SystemDialog(onDismissRequest={selected=0},caption="SYSTEM / ITEM DETAILS",tone=rarityTone(item.clean("rarity")),title={Text(item.clean("name"),color=rarityTone(item.clean("rarity")))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text(item.clean("rarity")+" · Quantity "+item.optInt("quantity"));if(item.clean("slot").isNotBlank())Text("Slot: "+item.clean("slot"));Text(item.clean("description"));if(item.optBoolean("equipped"))Text("Currently equipped",color=cyan)}},confirmButton={if(item.optBoolean("equippable"))SystemTextAction(onClick={equip(item.optInt("id"),item.optBoolean("equipped"));selected=0},enabled=enabled){Text(if(item.optBoolean("equipped"))"Unequip" else "Equip")}},dismissButton={SystemTextAction(onClick={selected=0}){Text("Close")}})
}
