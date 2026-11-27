package com.wozeky.watchlog

import android.app.Activity
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.*
import androidx.wear.input.RemoteInputIntentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Blue=Color(0xFF2563EB)
private val Panel=Color(0xFF1C1C1E)
private val Muted=Color(0xFFB1B5BF)
private val Green=Color(0xFF54E5A0)
private const val INPUT_KEY="watchlog_game_input"

class WearActivity: ComponentActivity() {
    private lateinit var store: Store
    private var entries by mutableStateOf(emptyList<Entry>())
    private val receiver=object: BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { reload() }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store=Store.of(this)
        if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,IntentFilter("com.wozeky.watchlog.REFRESH"),Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(receiver,IntentFilter("com.wozeky.watchlog.REFRESH"))
        reload(); Sync.init(this)
        setContent { MaterialTheme { WatchApp() } }
    }
    override fun onResume() { super.onResume(); if(::store.isInitialized) reload() }
    override fun onDestroy() { unregisterReceiver(receiver); super.onDestroy() }
    private fun reload() { entries=store.list() }

    @Composable private fun WatchApp() {
        var mode by remember { mutableStateOf(Mode.WATCHED) }
        var current by remember { mutableStateOf<String?>(null) }
        var queue by remember { mutableStateOf(false) }
        var filter by remember { mutableStateOf("all") }
        var message by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }
        val scope=rememberCoroutineScope()
        val input=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if(result.resultCode!=Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val returned=result.data ?: return@rememberLauncherForActivityResult
            val raw=RemoteInput.getResultsFromIntent(returned)?.getCharSequence(INPUT_KEY)?.toString().orEmpty()
            if(raw.isBlank()) return@rememberLauncherForActivityResult
            val selected=mode
            saving=true
            scope.launch {
                val outcome=withContext(Dispatchers.IO) { store.addBatch(raw,selected) }
                saving=false; reload(); Sync.kick(this@WearActivity)
                message="${outcome.added} eklendi · ${outcome.duplicate} tekrar"
            }
        }
        val selected=entries.firstOrNull { it.id==current }
        BackHandler(enabled=queue||current!=null) {
            if(current!=null) current=null else queue=false
        }
        val listState=rememberScalingLazyListState()
        val screenKey=when { selected!=null->selected.id; queue->"queue-$filter"; else->"home" }
        key(screenKey) {
            Scaffold(
                modifier=Modifier.fillMaxSize().background(Color.Black),
                timeText={ TimeText() },
                positionIndicator={ if(queue || selected!=null) PositionIndicator(scalingLazyListState=listState) }
            ) {
                val state=rememberScalingLazyListState()
                ScalingLazyColumn(modifier=Modifier.fillMaxSize().background(Color.Black),
                    state=if(queue||selected!=null) listState else state,
                    horizontalAlignment=Alignment.CenterHorizontally,
                    contentPadding=PaddingValues(horizontal=12.dp,vertical=22.dp),
                    verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    when {
                        selected!=null -> {
                            item { Text(selected.title,fontSize=17.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis) }
                            item { Text(selected.mode.label+" · "+selected.state.label,color=status(selected),fontSize=12.sp,textAlign=TextAlign.Center) }
                            if(selected.query!=selected.title) item { Text(selected.query,color=Muted,fontSize=11.sp,textAlign=TextAlign.Center) }
                            item { Action("Türü değiştir",Panel) {
                                // Changing the mode reopens the local confirmation; never modifies the website.
                                store.change(selected.id,mode=if(selected.mode==Mode.WATCHED) Mode.COMPLETED else Mode.WATCHED,state=State.PENDING)
                                reload(); Sync.kick(this@WearActivity)
                            } }
                            if(selected.state==State.PENDING || selected.state==State.FAILED) item {
                                Action("Tekrar eşitle",Blue) { store.change(selected.id,state=State.PENDING); reload(); Sync.kick(this@WearActivity); message="Eşitleme kuyruğa alındı" }
                            }
                            item { Text("Backloggd işlemini telefonda tamamla",fontSize=11.sp,color=Muted,textAlign=TextAlign.Center) }
                            item { Action("Geri",Panel) { current=null } }
                        }
                        queue -> {
                            val filtered=entries.filter { e ->
                                when(filter) { "pending"->e.state==State.PENDING; "failed"->e.state==State.FAILED; "done"->e.state==State.DONE||e.state==State.ALREADY; else->true }
                            }
                            item { Text("Kuyruk · ${filtered.size}",fontSize=17.sp,fontWeight=FontWeight.Bold) }
                            item { Action(when(filter) {"pending"->"Bekleyenler";"failed"->"Hatalılar";"done"->"Onaylananlar";else->"Tümü"},Blue) {
                                filter=when(filter) {"all"->"pending";"pending"->"done";"done"->"failed";else->"all"}
                            } }
                            if(filtered.isEmpty()) item { Text("Henüz kayıt yok",color=Muted,fontSize=12.sp) }
                            items(filtered,key={it.id}) { e ->
                                Chip(onClick={current=e.id},modifier=Modifier.fillMaxWidth(),
                                    colors=ChipDefaults.chipColors(backgroundColor=Panel,contentColor=Color.White),
                                    icon={ Box(Modifier.size(9.dp).background(status(e),CircleShape)) },
                                    label={ Text(e.title,maxLines=1,overflow=TextOverflow.Ellipsis) },
                                    secondaryLabel={ Text(e.mode.label+" · "+e.state.label,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis) })
                            }
                            item { Action("Ana ekran",Panel) { queue=false } }
                        }
                        else -> {
                            val pending=entries.count { it.state==State.PENDING||it.state==State.FAILED }
                            item { Text("WatchLog",fontWeight=FontWeight.Bold,fontSize=19.sp) }
                            item { Text("OYUN GÜNLÜĞÜ",color=Muted,fontSize=9.sp,letterSpacing=1.sp) }
                            item { Action(if(saving) "Kaydediliyor..." else "+ Oyun ekle",Blue) {
                                if(!saving) {
                                    try {
                                        val remote=RemoteInput.Builder(INPUT_KEY).setLabel("Oyun adları (virgülle ayır)").build()
                                        val intent=RemoteInputIntentHelper.createActionRemoteInputIntent()
                                        RemoteInputIntentHelper.putRemoteInputsExtra(intent,listOf(remote))
                                        input.launch(intent)
                                    } catch(_: Exception) {
                                        startActivity(Intent(this@WearActivity,MainActivity::class.java)
                                            .putExtra("input_direct",true).putExtra("input_mode",mode.name))
                                    }
                                }
                            } }
                            item {
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                    CompactChip(onClick={mode=Mode.WATCHED},modifier=Modifier.weight(1f),
                                        colors=ChipDefaults.chipColors(backgroundColor=if(mode==Mode.WATCHED) Color(0xFF166534) else Panel,contentColor=Color.White),
                                        label={Text("İzledim",fontSize=10.sp,maxLines=1)})
                                    CompactChip(onClick={mode=Mode.COMPLETED},modifier=Modifier.weight(1f),
                                        colors=ChipDefaults.chipColors(backgroundColor=if(mode==Mode.COMPLETED) Color(0xFF166534) else Panel,contentColor=Color.White),
                                        label={Text("Bitirdim",fontSize=10.sp,maxLines=1)})
                                }
                            }
                            item { Action("Kuyruk ($pending/${entries.size})",Panel) { queue=true;filter="all" } }
                            if(message.isNotBlank()) item { Text(message,color=Green,fontSize=11.sp,textAlign=TextAlign.Center) }
                            item { Action("Telefonu eşitle",Panel) { Sync.kick(this@WearActivity); message="Eşitleme kuyruğa alındı" } }
                        }
                    }
                }
            }
        }
    }
    private fun status(e: Entry)=when(e.state) {
        State.PENDING->Color(0xFFFACC15)
        State.FAILED->Color(0xFFFF7777)
        State.DONE,State.ALREADY->Green
    }
    @Composable private fun Action(label: String, color: Color, action: ()->Unit) {
        Chip(onClick=action,modifier=Modifier.fillMaxWidth(),
            colors=ChipDefaults.chipColors(backgroundColor=color,contentColor=Color.White),
            label={ Text(label,fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis) })
    }
}
