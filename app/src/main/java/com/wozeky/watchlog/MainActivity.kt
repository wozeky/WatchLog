package com.wozeky.watchlog

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val bg = Color.rgb(16,20,22)
    private val surface = Color.rgb(30,40,43)
    private val accent = Color.rgb(107,230,177)
    private val subtle = Color.rgb(166,184,184)
    private val ink = Color.rgb(237,245,244)
    private val warning = Color.rgb(255,193,123)
    private val danger = Color.rgb(255,147,148)
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private var watch = false
    private var page = "home"
    private var current: String? = null
    private var filter = "all"
    private var selectedMode = Mode.WATCHED
    private var addText = ""
    private val refresh = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if(page == "home") home() else if(page == "list") showList(filter)
            else if(page == "detail") current?.let { detail(it) }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store.of(this); watch = Sync.isWatch(this)
        window.statusBarColor = bg; window.navigationBarColor = bg
        if(Build.VERSION.SDK_INT >= 33) registerReceiver(refresh,IntentFilter("com.wozeky.watchlog.REFRESH"),Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(refresh,IntentFilter("com.wozeky.watchlog.REFRESH"))
        Sync.init(this)
        addText = savedInstanceState?.getString("draft") ?: ""
        selectedMode = savedInstanceState?.getString("mode")?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.WATCHED
        if(savedInstanceState?.getString("page") == "add") addScreen() else home()
        processShare(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); processShare(intent) }
    override fun onResume() {
        super.onResume()
        if(::store.isInitialized) {
            if(page == "home") home()
            if(page == "list") showList(filter)
            if(page == "detail") current?.let { detail(it) }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("draft",addText); outState.putString("mode",selectedMode.name); outState.putString("page",page)
    }
    override fun onDestroy() { unregisterReceiver(refresh); super.onDestroy() }
    @Deprecated("Activity navigation")
    override fun onBackPressed() {
        when(page) { "detail" -> showList(filter); "home" -> super.onBackPressed(); else -> home() }
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int=20) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun screen(name: String, heading: String, subtitle: String?=null) {
        page = name
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport=true; clipToPadding=false }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val side = if(watch) 24 else 24
            setPadding(dp(side),dp(if(watch) 32 else 24),dp(side),dp(if(watch) 36 else 24))
        }
        scroll.addView(root,ViewGroup.LayoutParams(-1,-2))
        setContentView(scroll)
        text(heading,if(watch) 21 else 30,ink,true)
        subtitle?.let { text(it,if(watch) 12 else 14,subtle) }
    }
    private fun text(value: String, size: Int=14, color: Int=ink, bold: Boolean=false): TextView {
        val t = TextView(this).apply {
            setText(value); textSize=size.toFloat(); setTextColor(color); gravity=Gravity.CENTER
            if(bold) setTypeface(typeface,Typeface.BOLD)
            setPadding(0,dp(4),0,dp(5))
        }
        root.addView(t,LinearLayout.LayoutParams(-1,-2))
        return t
    }
    private fun button(label: String, primary: Boolean=false, action: () -> Unit): Button {
        val b=Button(this).apply {
            text=label; isAllCaps=false; textSize=if(watch) 13f else 16f
            setTextColor(if(primary) bg else ink)
            background=shape(if(primary) accent else surface,24)
            backgroundTintList=null
            minHeight=dp(48); minimumHeight=dp(48); minWidth=0; minimumWidth=0
            setPadding(dp(9),dp(9),dp(9),dp(9))
            setOnClickListener { action() }
            stateListAnimator=null
        }
        root.addView(b, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(7) })
        return b
    }
    private fun toast(s: String) = Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun home() {
        val items = store.list()
        val waiting = items.count { it.state == State.PENDING }
        val failed = items.count { it.state == State.FAILED }
        val done = items.count { it.state == State.DONE || it.state == State.ALREADY }
        screen("home","WatchLog",if(watch) "OYUN GÜNLÜĞÜ" else "Saatinle senkronize oyun günlüğü")
        button("+ Oyun ekle",true) { selectedMode=Mode.WATCHED; addScreen() }
        button("Bekleyen  •  $waiting") { showList("pending") }
        button("Aktarılan  •  $done") { showList("done") }
        if(failed > 0) button("Başarısız  •  $failed") { showList("failed") }
        button("Tüm oyunlar  •  ${items.size}") { showList("all") }
        button(if(watch) "Telefonu eşitle" else "Şimdi eşitle") { Sync.kick(this); toast("Eşitleme kuyruğa alındı") }
        if(!watch) button("Yedekle / geri yükle") { backupScreen() }
        button("Yardım") { help() }
        if(!watch && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            button("Bildirimleri aç") { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),7) }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==7) { Sync.reminder(this); home() }
    }
    private fun edit(hintText: String, initial: String, multi: Boolean=false): EditText {
        val e = EditText(this).apply {
            hint=hintText; setText(initial); setHintTextColor(subtle); setTextColor(ink); textSize=if(watch) 15f else 17f
            inputType=InputType.TYPE_CLASS_TEXT or (if(multi) InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES else 0)
            minLines=if(multi) 3 else 1; maxLines=if(multi) 5 else 1
            setPadding(dp(12),dp(10),dp(12),dp(10)); background=shape(surface,16)
        }
        root.addView(e,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
        return e
    }
    private fun addScreen() {
        screen("add","Oyun ekle","Birden fazla: yeni satır veya ;")
        val e = edit("Örn. FNAF 6",addText,true)
        e.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { addText=s?.toString().orEmpty() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        text("Varsayılan: İzledim",12,subtle)
        lateinit var watched: Button
        lateinit var completed: Button
        fun paint() {
            watched.text = (if(selectedMode==Mode.WATCHED) "● " else "○ ") + "İzledim"
            completed.text = (if(selectedMode==Mode.COMPLETED) "● " else "○ ") + "Oynayıp bitirdim"
            watched.setTextColor(if(selectedMode==Mode.WATCHED) accent else ink)
            completed.setTextColor(if(selectedMode==Mode.COMPLETED) accent else ink)
        }
        watched=button("İzledim") { selectedMode=Mode.WATCHED; paint() }
        completed=button("Oynayıp bitirdim") { selectedMode=Mode.COMPLETED; paint() }
        paint()
        button("Kaydet",true) {
            if(addText.isBlank()) { toast("Oyun adı yaz"); return@button }
            val result=store.addBatch(addText,selectedMode)
            if(result.added==0) { toast("Yeni kayıt yok • ${result.duplicate} tekrar, ${result.invalid} geçersiz"); return@button }
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(e.windowToken,0)
            addText=""; Sync.kick(this)
            toast("${result.added} kaydedildi • ${result.duplicate} tekrar • ${result.invalid} geçersiz")
            showList("pending")
        }
        button("Geri") { home() }
    }
    private fun showList(f: String) {
        filter=f
        val entries=store.list().filter {
            when(f) { "pending"->it.state==State.PENDING; "failed"->it.state==State.FAILED; "done"->it.state==State.DONE||it.state==State.ALREADY; else->true }
        }
        screen("list",when(f) {"pending"->"Bekleyen";"done"->"Aktarılan";"failed"->"Başarısız";else->"Tüm oyunlar"},"${entries.size} oyun")
        if(entries.isEmpty()) text("Henüz kayıt yok",14,subtle)
        for(e in entries) {
            button("${e.title}\n${e.mode.label} · ${e.state.label}") { detail(e.id) }
        }
        if(f=="failed" && entries.isNotEmpty()) button("Tümünü tekrar dene",true) {
            entries.forEach { store.change(it.id,state=State.PENDING) }; Sync.kick(this); showList("pending")
        }
        button("Geri") { home() }
    }
    private fun change(id: String, query: String?=null, slug: String?=null, state: State?=null, mode: Mode?=null) {
        if(store.change(id,query,slug,state,mode)) { Sync.kick(this); detail(id) }
        else toast("Bu oyun başka kayıtta var veya bağlantı geçersiz.")
    }
    private fun detail(id: String) {
        val e=store.get(id) ?: run { showList(filter); return }
        current=id
        screen("detail",e.title,e.mode.label)
        text(e.state.label,14,when(e.state){State.DONE,State.ALREADY->accent;State.FAILED->danger;else->warning},true)
        if(e.query!=e.title) text("Aranacak: ${e.query}",12,subtle)
        if(e.slug.isNotBlank()) text("Eşleşti: ${e.slug}",12,accent)
        if(e.state==State.DONE || e.state==State.ALREADY) {
            text("Backloggd kaydı senin onayınla tamamlandı.",12,subtle)
            button("Tekrar beklemeye al") {
                AlertDialog.Builder(this).setTitle("Tekrar aç?")
                    .setMessage("Mevcut Backloggd kaydı silinmez. Yeniden eklemeden önce kontrol et.")
                    .setNegativeButton("Vazgeç",null).setPositiveButton("Aç") { _,_ -> change(id,state=State.PENDING) }.show()
            }
        } else {
            if(e.state==State.FAILED) button("Tekrar dene",true) { change(id,state=State.PENDING) }
            button(if(e.slug.isBlank()) "Backloggd’da ara" else "Backloggd’da aç",!watch) { openGame(e) }
            if(watch) text("Telefon uygulamasında tamamlayabilirsin.",12,subtle)
            button("Eşleşmeyi seç / düzelt") { matchScreen(id) }
            if(!watch) button("Oyun bağlantısını ekle") { linkDialog(id) }
            text(e.mode.instructions,12,subtle)
            text("Süre ve tarih bilinmiyorsa boş bırak. Önce mevcut kaydını kontrol et.",12,subtle)
            button("Kaydettim ✓") { confirm(id,State.DONE) }
            button("Zaten kayıtlı") { confirm(id,State.ALREADY) }
            button("Başarısız işaretle") { change(id,state=State.FAILED) }
            button("Türü değiştir") {
                change(id,mode=if(e.mode==Mode.WATCHED) Mode.COMPLETED else Mode.WATCHED)
            }
        }
        button("Geri") { showList(filter) }
    }
    private fun confirm(id: String, state: State) {
        val e=store.get(id) ?: return
        if(e.slug.isNotBlank() && store.list().any { it.id!=id && it.slug==e.slug && (it.state==State.DONE || it.state==State.ALREADY) }) {
            if(state==State.DONE) { toast("Bu bağlantı zaten kayıtlı. Zaten kayıtlı seçeneğini kullan."); return }
        }
        AlertDialog.Builder(this).setTitle(if(state==State.DONE) "Backloggd’da kaydedildi mi?" else "Hesabında zaten var mı?")
            .setMessage("Sadece gerçek Backloggd kaydını kontrol ettikten sonra onayla. WatchLog siteye otomatik yazmaz.")
            .setNegativeButton("Vazgeç",null).setPositiveButton("Onayla") { _,_ -> change(id,state=state) }.show()
    }
    private fun matchScreen(id: String) {
        val e=store.get(id) ?: return
        screen("match","Eşleşme","Yerel öneriler · doğrula")
        val candidates=Match.suggestions(e.query,store.list().filter { it.slug.isNotBlank() }.map { it.query })
        if(candidates.isEmpty()) text("Yerel öneri yok. Tam oyun adını yazıp Backloggd’da ara.",12,subtle)
        for(t in candidates) button(t) { change(id,query=t,slug="") }
        val custom=edit("Oyun adı",e.query)
        button("Bu adı kullan",true) {
            val q=custom.text.toString().trim()
            if(q.isNotEmpty()) change(id,query=q,slug="")
        }
        button("Geri") { detail(id) }
    }
    private fun openGame(e: Entry) {
        val url=if(e.slug.isNotBlank()) "https://backloggd.com/games/${e.slug}/"
            else "https://backloggd.com/search/games/${Uri.encode(e.query)}"
        try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
        catch(_: ActivityNotFoundException) { toast("Tarayıcı bulunamadı. Telefonundaki WatchLog'u aç.") }
    }
    private fun linkDialog(id: String, initial: String="") {
        val e=store.get(id) ?: return
        val layout=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),0,dp(18),0) }
        val input=EditText(this).apply { hint="https://backloggd.com/games/…"; setText(initial); inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        layout.addView(input)
        AlertDialog.Builder(this).setTitle("Oyun sayfasını eşleştir").setMessage("${e.title} için doğruladığın Backloggd oyun bağlantısını yapıştır.")
            .setView(layout).setNegativeButton("Vazgeç",null).setPositiveButton("Eşleştir") { _,_ ->
                val slug=Match.slug(input.text.toString())
                if(slug==null) toast("Geçerli Backloggd oyun bağlantısı değil.") else change(id,slug=slug)
            }.show()
    }
    private fun processShare(intent: Intent?) {
        if(intent?.action!=Intent.ACTION_SEND) return
        val url=intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        intent.action=null
        val slug=Match.slug(url)
        if(slug==null) { toast("Yalnızca Backloggd oyun bağlantısı desteklenir."); return }
        val choices=store.list().filter { it.state==State.PENDING || it.state==State.FAILED }
        if(choices.isEmpty()) { toast("Önce WatchLog'a oyun ekle."); return }
        AlertDialog.Builder(this).setTitle("Hangi oyunla eşleşsin?")
            .setItems(choices.map { it.title }.toTypedArray()) { _,i -> linkDialog(choices[i].id,url) }
            .setNegativeButton("Vazgeç",null).show()
    }
    private fun backupScreen() {
        screen("backup","Yedekleme","Kayıtlarını kaybetme")
        text("Güncelleme veya cihaz değişiminden önce oyunlarını bir JSON dosyasına kaydet. Şifre ve oturum bilgisi içermez.",14,subtle)
        button("Dosyaya yedekle",true) {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type="application/json"
                putExtra(Intent.EXTRA_TITLE,"WatchLog-yedek.json")
            },70)
        }
        button("Yedeği geri yükle") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type="application/json"
            },71)
        }
        button("Geri") { home() }
    }
    @Deprecated("Storage Access Framework")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK || requestCode !in 70..71) return
        val uri=data?.data ?: return
        // SAF reads/writes only the file selected by the user, never a hidden remote service.
        if(requestCode==70) {
            val result=runCatching {
                val array=JSONArray()
                store.list().forEach { array.put(JSONObject(it.toJson())) }
                val bytes=JSONObject().put("version",1).put("records",array).toString(2).toByteArray(Charsets.UTF_8)
                val stream=contentResolver.openOutputStream(uri,"wt") ?: error("Dosya açılamadı")
                stream.use { it.write(bytes) }
            }
            toast(if(result.isSuccess) "Yedek kaydedildi" else "Yedek kaydedilemedi")
        } else {
            val result=runCatching {
                val stream=contentResolver.openInputStream(uri) ?: error("Dosya açılamadı")
                val bytes=stream.use { input ->
                    val out=java.io.ByteArrayOutputStream()
                    val buffer=ByteArray(8192)
                    while(true) {
                        val n=input.read(buffer)
                        if(n<0) break
                        require(out.size()+n<=5_000_000)
                        out.write(buffer,0,n)
                    }
                    out.toByteArray()
                }
                val json=JSONObject(String(bytes,Charsets.UTF_8))
                require(json.getInt("version")==1)
                val array=json.getJSONArray("records")
                val records=(0 until array.length()).map { Entry.parse(array.getJSONObject(it).toString()) ?: error("Geçersiz kayıt") }
                store.restore(records)
            }
            if(result.isSuccess) { Sync.kick(this); toast("${result.getOrThrow()} kayıt geri yüklendi"); home() }
            else toast("Geçersiz veya okunamayan yedek; mevcut oyunlar korundu")
        }
    }
    private fun help() {
        screen("help","Nasıl çalışır?")
        text("1. WatchLog-Wear APK'sını saate, WatchLog-Phone APK'sını telefona yükle (aynı sürüm). Galaxy Wearable ile cihazların eşleşmiş olsun.",14,ink)
        text("2. Saatte çevrimdışı oyun ekle. Bağlantı gelince kayıtlar Data Layer ile telefona ulaşır.",14,ink)
        text("3. Telefonda bekleyen oyunu aç, Backloggd’da ara ve resmi sitede kendi hesabınla giriş yap.",14,ink)
        text("4. Önce mevcut kaydı kontrol et. İzledim → Medium / Watched; oynayıp bitirdim → Played / Completed. Kaydet ve WatchLog’da onayla.",14,ink)
        text("WatchLog şifre veya çerez saklamaz. Backloggd’a kendiliğinden yazmaz. Oyunlar cihazında saklanır.",13,subtle)
        if(!watch) button("Backloggd’u aç",true) {
            try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://backloggd.com/"))) }
            catch(_:ActivityNotFoundException){ toast("Tarayıcı bulunamadı") }
        }
        button("Geri") { home() }
    }
}
