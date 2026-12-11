package com.ledgerly.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import org.json.JSONObject
import kotlin.math.abs

val Pine=Color(0xFF173F36)
val Leaf=Color(0xFFCDEB9C)
val Coral=Color(0xFFEBA78C)
val Ink=Color(0xFF20392F)
val Cream=Color(0xFFF6F6EF)
val Muted=Color(0xFF6A796F)
val Danger=Color(0xFFB2453E)

@Composable fun LedgerlyTheme(dark:Boolean,content:@Composable ()->Unit) {
    val scheme=if(dark) darkColorScheme(primary=Leaf,onPrimary=Pine,primaryContainer=Color(0xFF254D41),onPrimaryContainer=Leaf,background=Color(0xFF101F1B),surface=Color(0xFF192D26),surfaceVariant=Color(0xFF263D32),onBackground=Color(0xFFF1F3E9),onSurface=Color(0xFFF1F3E9),onSurfaceVariant=Color(0xFFB3C2B5),outline=Color(0xFF567062),error=Color(0xFFFFB4AB)) else lightColorScheme(primary=Pine,onPrimary=Color.White,primaryContainer=Leaf,onPrimaryContainer=Pine,background=Cream,surface=Color.White,surfaceVariant=Color(0xFFEAF0E3),onBackground=Ink,onSurface=Ink,onSurfaceVariant=Muted,outline=Color(0xFFBCC8B8),error=Danger)
    MaterialTheme(colorScheme=scheme,typography=Typography(headlineLarge=androidx.compose.ui.text.TextStyle(fontSize=34.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1.3).sp),headlineMedium=androidx.compose.ui.text.TextStyle(fontSize=28.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp),titleLarge=androidx.compose.ui.text.TextStyle(fontSize=21.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.4).sp),bodyLarge=androidx.compose.ui.text.TextStyle(fontSize=15.sp,lineHeight=23.sp),labelSmall=androidx.compose.ui.text.TextStyle(fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)),shapes=Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(20.dp),large=RoundedCornerShape(28.dp)),content=content)
}
@Composable fun Eyebrow(text:String,color:Color=MaterialTheme.colorScheme.onSurfaceVariant){Text(text.uppercase(),style=MaterialTheme.typography.labelSmall,color=color)}
@Composable fun SectionTitle(title:String,action:String="",onClick:()->Unit={}){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));if(action.isNotEmpty())TextButton(onClick){Text(action,fontSize=12.sp);Icon(Icons.AutoMirrored.Rounded.ArrowForward,null,Modifier.size(15.dp))}}}
@Composable fun Tile(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){Surface(modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp),content=content)}}
@Composable fun Badge(text:String,color:Color=MaterialTheme.colorScheme.primary){Text(text,Modifier.background(color.copy(alpha=.09f),RoundedCornerShape(50)).padding(horizontal=10.dp,vertical=5.dp),color=color,fontSize=11.sp,fontWeight=FontWeight.Medium)}
@Composable fun EmptyState(title:String,body:String,icon:ImageVector=Icons.Rounded.AutoAwesome){Column(Modifier.fillMaxWidth().padding(vertical=28.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){Icon(icon,null,Modifier.size(38.dp),MaterialTheme.colorScheme.primary);Text(title,fontWeight=FontWeight.SemiBold);Text(body,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)}}
@Composable fun ErrorCard(message:String,onRetry:(()->Unit)?=null){if(message.isNotBlank())Surface(color=MaterialTheme.colorScheme.errorContainer,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(16.dp)){Text(message,color=MaterialTheme.colorScheme.onErrorContainer,fontSize=13.sp,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite});if(onRetry!=null)TextButton(onRetry){Text("Try again")}}}}
@Composable fun BusyButton(text:String,busy:Boolean,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true){Button(onClick,enabled=enabled&&!busy,modifier=modifier.heightIn(min=54.dp),shape=RoundedCornerShape(16.dp)){if(busy){CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp))};Text(if(busy)"Please wait…" else text,fontWeight=FontWeight.SemiBold)}}
@Composable fun IconTile(icon:ImageVector,color:Color=MaterialTheme.colorScheme.primary){Box(Modifier.size(44.dp).background(color.copy(alpha=.1f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(icon,null,Modifier.size(22.dp),tint=color)}}
@Composable fun DetailLine(label:String,value:String,emphasis:Boolean=false){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.Top){Text(label,Modifier.weight(1f),fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,Modifier.weight(1.2f),fontSize=14.sp,fontWeight=if(emphasis)FontWeight.Bold else FontWeight.Medium,textAlign=androidx.compose.ui.text.style.TextAlign.End)}}
@Composable fun Skeleton(){val transition=rememberInfiniteTransition(label="Loading");val alpha by transition.animateFloat(.35f,.85f,infiniteRepeatable(tween(800),RepeatMode.Reverse),label="Loading pulse");Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(20.dp)){Box(Modifier.size(170.dp,25.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(8.dp)));repeat(3){Box(Modifier.fillMaxWidth().height(if(it==0)200.dp else 110.dp).alpha(alpha).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(24.dp)))}}}
@Composable fun CashChart(rows:List<JSONObject>){
    if(rows.isEmpty()){EmptyState("Your story starts here","Cash movements will appear as you record entries.",Icons.Rounded.BarChart);return}
    var started by remember {mutableStateOf(false)};LaunchedEffect(Unit){started=true};val progress by animateFloatAsState(if(started)1f else 0f,tween(650),label="Cash flow")
    val primary=MaterialTheme.colorScheme.primary;val grid=MaterialTheme.colorScheme.outline.copy(alpha=.22f)
    val max=rows.maxOf {maxOf(abs(it.n("incoming").toDouble()),abs(it.n("outgoing").toDouble()),1.0)}.toFloat()
    val negative=rows.any {it.n("incoming")<0||it.n("outgoing")<0}
    val desc=rows.joinToString("; "){"${it.s("month")}: received ${rupees(it.n("incoming"))}, paid ${rupees(it.n("outgoing"))}"}
    Canvas(Modifier.fillMaxWidth().height(170.dp).semantics{contentDescription=desc}){
        val base=if(negative)size.height*.6f else size.height-6.dp.toPx();val available=if(negative)size.height*.37f else size.height*.85f
        repeat(4){val y=base-it*available/3;drawLine(grid,Offset(0f,y),Offset(size.width,y),1.dp.toPx())}
        val slot=size.width/rows.size;val width=minOf(16.dp.toPx(),slot*.25f)
        rows.forEachIndexed {i,row->listOf("incoming" to primary,"outgoing" to Coral).forEachIndexed{j,(key,color)->val h=row.n(key).toFloat()/max*available*progress;drawRoundRect(color,Offset(slot*i+slot*.22f+j*(width+4.dp.toPx()),minOf(base,base-h)),Size(width,abs(h).coerceAtLeast(1f)),CornerRadius(4.dp.toPx()))}}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround){rows.forEach{Text(it.s("month").takeLast(2).let{m->listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec").getOrElse((m.toIntOrNull()?:1)-1){m}},fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
    Row(horizontalArrangement=Arrangement.spacedBy(16.dp)){Badge("● Received",primary);Badge("● Paid",Color(0xFFAA6148))}
}
@Composable fun ExpenseRing(rows:List<JSONObject>){val positive=rows.filter{it.n("amount")>0};val total=positive.sumOf{it.n("amount")};if(total==0L){EmptyState("No expenses yet","Your expense mix will appear here.");return};val colors=listOf(MaterialTheme.colorScheme.primary,Color(0xFF88A77D),Coral,Color(0xFFBDB1D0),Color(0xFFB6C9BE));Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(20.dp)){Box(Modifier.size(116.dp),contentAlignment=Alignment.Center){Canvas(Modifier.fillMaxSize().semantics{contentDescription="Recorded expense breakdown"}){var angle=-90f;positive.forEachIndexed{i,r->val sweep=r.n("amount").toFloat()/total*360;drawArc(colors[i%colors.size],angle,sweep-1,false,style=androidx.compose.ui.graphics.drawscope.Stroke(17.dp.toPx(),cap=StrokeCap.Butt));angle+=sweep}};Text(shortMoney(total),fontWeight=FontWeight.Bold,fontSize=15.sp)};Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)){positive.take(4).forEachIndexed{i,r->Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(7.dp).background(colors[i%colors.size],CircleShape));Spacer(Modifier.width(7.dp));Text(r.s("category"),fontSize=11.sp,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,modifier=Modifier.weight(1f));Text("${(r.n("amount").toDouble()/total*100).toInt()}%",fontSize=11.sp)}}}}}
