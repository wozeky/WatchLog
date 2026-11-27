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
import androidx.browser.customtabs.CustomTabsIntent
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val bg = Color.BLACK
    private val surface = Color.rgb(28,28,30)
    private val accent = Color.rgb(96,165,250)
    private val subtle = Color.rgb(166,174,192)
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
    private val batchPrefs by lazy { getSharedPreferences("transfer_batch",MODE_PRIVATE) }
    private var batchIds = emptyList<String>()
    private var batchIndex = 0
    private var openedFor = ""
    private var openedSlug = ""
    private var matchingBatch = false
    private val refresh = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if(page == "home") home() else if(page == "list") showList(filter)
            else if(page == "detail") current?.let { detail(it) }
            else if(page == "batch") showBatch()
            else if(page=="match" && intent?.action=="com.wozeky.watchlog.CATALOG" && root.findFocus() !is EditText)
                current?.let { matchScreen(it,matchingBatch) }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store.of(this); watch = Sync.isWatch(this)
        window.statusBarColor = bg; window.navigationBarColor = bg
        val refreshFilter=IntentFilter("com.wozeky.watchlog.REFRESH").apply { addAction("com.wozeky.watchlog.CATALOG") }
        if(Build.VERSION.SDK_INT >= 33) registerReceiver(refresh,refreshFilter,Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(refresh,refreshFilter)
        Sync.init(this)
        addText = savedInstanceState?.getString("draft") ?: ""
        selectedMode = savedInstanceState?.getString("mode")?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.WATCHED
        restoreBatch()
        when {
            watch && intent.getBooleanExtra("input_direct",false) -> {
                selectedMode=intent.getStringExtra("input_mode")?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.WATCHED
                addScreen()
            }
            !watch && (intent.getBooleanExtra("transfer_batch",false) || savedInstanceState?.getString("page")=="batch") -> {
                intent.removeExtra("transfer_batch"); startBatch()
            }
            savedInstanceState?.getString("page") == "add" -> addScreen()
            else -> home()
        }
        processShare(intent)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        if(!watch && intent.getBooleanExtra("transfer_batch",false)) { intent.removeExtra("transfer_batch"); startBatch() }
        processShare(intent)
    }
    override fun onResume() {
        super.onResume()
        if(::store.isInitialized) {
            if(page == "home") home()
            if(page == "list") showList(filter)
            if(page == "detail") current?.let { detail(it) }
            if(page == "batch") showBatch()
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("draft",addText); outState.putString("mode",selectedMode.name); outState.putString("page",page)
    }
    override fun onDestroy() { unregisterReceiver(refresh); super.onDestroy() }
    @Deprecated("Activity navigation")
    override fun onBackPressed() {
        when(page) {
            "detail" -> showList(filter)
            "match" -> if(matchingBatch) showBatch() else current?.let { detail(it) } ?: home()
            "home" -> super.onBackPressed()
            else -> home()
        }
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
        val choices=if(watch) 0 else items.count { isPending(it) && it.slug.isBlank() && Catalog.games(this,it.query).size>1 }
        screen("home","WatchLog",if(watch) "OYUN GÜNLÜĞÜ" else "AKTARIM MERKEZİ · 1.2")
        if(!watch) {
            text("$waiting bekliyor   •   $done onaylandı",18,ink,true)
            text("$choices seçim gerekli   •   $failed hata",13,subtle)
        }
        if(!watch && waiting+failed>0) {
            val label=if(batchIds.isNotEmpty() && batchIndex<batchIds.size) "Toplu aktarımı sürdür" else "Toplu Backloggd aktarımı"
            button("$label  •  ${waiting+failed}",true) { startBatch() }
        }
        button("+ Oyun ekle",watch || waiting+failed==0) { selectedMode=Mode.WATCHED; addScreen() }
        button("Bekleyen  •  $waiting") { showList("pending") }
        button("Aktarılan  •  $done") { showList("done") }
        if(!watch && choices>0) button("Seçim gerekli  •  $choices") { showList("choice") }
        if(failed > 0) button("Başarısız  •  $failed") { showList("failed") }
        button("Tüm oyunlar  •  ${items.size}") { showList("all") }
        button(if(watch) "Telefonu eşitle" else "Şimdi eşitle") { Sync.kick(this); toast("Eşitleme kuyruğa alındı") }
        if(!watch) {
            button("Çevrimiçi katalog · "+if(Catalog.enabled(this)) "Açık" else "Kapalı") { catalogScreen() }
            button("Yedekle / geri yükle") { backupScreen() }
        }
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
        screen("add","Oyun ekle","Birden fazla: virgül, yeni satır veya ;")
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
            when(f) { "pending"->it.state==State.PENDING; "failed"->it.state==State.FAILED; "choice"->isPending(it) && it.slug.isBlank() && Catalog.games(this,it.query).size>1; "done"->it.state==State.DONE||it.state==State.ALREADY; else->true }
        }
        screen("list",when(f) {"pending"->"Bekleyen";"done"->"Aktarılan";"failed"->"Başarısız";"choice"->"Seçim gerekli";else->"Tüm oyunlar"},"${entries.size} oyun")
        if(entries.isEmpty()) text("Henüz kayıt yok",14,subtle)
        if(!watch && (f=="pending" || f=="failed") && entries.isNotEmpty()) button("Toplu aktarımı başlat",true) { startBatch() }
        for(e in entries) {
            button("${e.title}\n${e.mode.label} · ${e.state.label}") { detail(e.id) }
        }
        if(f=="failed" && entries.isNotEmpty()) button("Tümünü tekrar dene",true) {
            entries.forEach { store.change(it.id,state=State.PENDING) }; Sync.kick(this); showList("pending")
        }
        button("Geri") { home() }
    }
    private fun change(id: String, query: String?=null, slug: String?=null, state: State?=null, mode: Mode?=null, fromBatch: Boolean=false) {
        if(store.change(id,query,slug,state,mode)) {
            Sync.kick(this)
            if (fromBatch) {
                // Linking a page already opened in the browser keeps the current confirmation.
                // Changing the title invalidates the previously opened candidate.
                if(query!=null || openedFor!=id) { openedFor=""; openedSlug="" }
                else if(!slug.isNullOrBlank()) openedSlug=slug
                persistBatch(); showBatch()
            } else detail(id)
        } else toast("Bu oyun başka kayıtta var veya bağlantı geçersiz.")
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
            val suggested=TransferGuide.candidate(e.query)
            if(e.slug.isBlank() && suggested!=null) text("Aday: ${suggested.title} · ${suggested.year}",12,accent)
            button(if(e.slug.isBlank() && suggested==null) "Backloggd’da ara" else "Backloggd’da aç",!watch) { openGame(e) }
            if(e.slug.isNotBlank() || suggested!=null) button("Başka sürüm ara") { openGame(e,true) }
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
    private fun matchScreen(id: String, fromBatch: Boolean=false) {
        val e=store.get(id) ?: return
        matchingBatch=fromBatch; current=id
        screen("match","Eşleşme","Oyun sürümünü doğrula")
        if(!watch && Catalog.enabled(this)) {
            val online=Catalog.games(this,e.query)
            text("WIKIDATA / IGDB",12,accent,true)
            if(online.isEmpty()) text(if(Catalog.fresh(this,e.query)) "Katalogda doğrudan oyun kimliği bulunamadı. Resmî aramayı kullan." else "Adaylar internet geldiğinde hazırlanacak.",13,subtle)
            online.forEach { game ->
                button(game.title+"\n"+game.description) { change(id,query=game.title,slug=game.slug,fromBatch=fromBatch) }
            }
            button("Katalog aramasını yenile") {
                Catalog.refresh(this,e.query); toast("Arama kuyruğa alındı"); matchScreen(id,fromBatch)
            }
            text("YEREL ÖNERİLER",12,subtle,true)
        } else if(!watch) button("Çevrimiçi kataloğu etkinleştir") { catalogScreen() }
        val candidates=Match.suggestions(e.query,store.list().filter { it.slug.isNotBlank() }.map { it.query })
        if(candidates.isEmpty()) text("Yerel öneri yok. Tam oyun adını yazıp Backloggd’da ara.",12,subtle)
        for(t in candidates) {
            val known=TransferGuide.candidate(t)
            button(if(known!=null) "$t · ${known.year}" else t) { change(id,query=t,slug="",fromBatch=fromBatch) }
        }
        val custom=edit("Oyun adı",e.query)
        button("Bu adı kullan",true) {
            val q=custom.text.toString().trim()
            if(q.isNotEmpty()) change(id,query=q,slug="",fromBatch=fromBatch)
        }
        button("Geri") { if(fromBatch) showBatch() else detail(id) }
    }
    // Native browser UI: the browser, not WatchLog, owns all login and website session data.
    private fun openBrowser(url: String): Boolean {
        val uri=Uri.parse(url)
        try {
            if(!watch) CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this,uri)
            else startActivity(Intent(Intent.ACTION_VIEW,uri))
            return true
        } catch(_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,uri))
                return true
            } catch(_: ActivityNotFoundException) {
                toast("Tarayıcı bulunamadı. Telefonundaki WatchLog'u aç.")
                return false
            }
        }
    }
    private fun destinationFor(e: Entry, search: Boolean=false): GameDestination {
        if(!watch && !search && e.slug.isBlank()) {
            val match=CatalogApi.exactCandidate(e.query,Catalog.games(this,e.query))
            if(match!=null) return GameDestination("https://backloggd.com/games/${match.slug}/",match.slug,match.title)
        }
        return TransferGuide.destination(e.query,e.slug,search)
    }
    private fun openGame(e: Entry, search: Boolean=false) {
        openBrowser(destinationFor(e,search).url)
    }
    private fun linkDialog(id: String, initial: String="", fromBatch: Boolean=false) {
        val e=store.get(id) ?: return
        val layout=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),0,dp(18),0) }
        val input=EditText(this).apply { hint="https://backloggd.com/games/…"; setText(initial); inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        layout.addView(input)
        AlertDialog.Builder(this).setTitle("Oyun sayfasını eşleştir").setMessage("${e.title} için doğruladığın Backloggd oyun bağlantısını yapıştır.")
            .setView(layout).setNegativeButton("Vazgeç",null).setPositiveButton("Eşleştir") { _,_ ->
                val slug=Match.slug(input.text.toString())
                if(slug==null) toast("Geçerli Backloggd oyun bağlantısı değil.") else change(id,slug=slug,fromBatch=fromBatch)
            }.show()
    }
    private fun processShare(intent: Intent?) {
        if(intent?.action!=Intent.ACTION_SEND) return
        val shared=intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        intent.action=null
        // The Android share text can contain a title plus URL. Accept only an exact official game URL.
        val url=shared.split(Regex("\\s+")).firstOrNull { Match.slug(it)!=null }
        if(url==null) { toast("Yalnızca Backloggd oyun bağlantısı desteklenir."); return }
        val choices=store.list().filter { it.state==State.PENDING || it.state==State.FAILED }
        if(choices.isEmpty()) { toast("Önce WatchLog'a oyun ekle."); return }
        val batchEntry=if(!watch) batchEntry() else null
        if(batchEntry!=null && (page=="batch" || openedFor==batchEntry.id)) {
            linkDialog(batchEntry.id,url,true)
            return
        }
        AlertDialog.Builder(this).setTitle("Hangi oyunla eşleşsin?")
            .setItems(choices.map { it.title }.toTypedArray()) { _,i -> linkDialog(choices[i].id,url) }
            .setNegativeButton("Vazgeç",null).show()
    }

    private fun restoreBatch() {
        batchIds=batchPrefs.getString("ids","").orEmpty().split(',').filter { it.isNotEmpty() }
        batchIndex=batchPrefs.getInt("index",0).coerceIn(0,batchIds.size)
        openedFor=batchPrefs.getString("opened_for","").orEmpty()
        openedSlug=batchPrefs.getString("opened_slug","").orEmpty()
    }
    private fun persistBatch() {
        batchPrefs.edit().putString("ids",batchIds.joinToString(",")).putInt("index",batchIndex)
            .putString("opened_for",openedFor).putString("opened_slug",openedSlug).apply()
    }
    private fun isPending(e: Entry) = e.state==State.PENDING || e.state==State.FAILED
    private fun batchEntry(): Entry? {
        val active=store.list().filter(::isPending).associateBy { it.id }
        val next=TransferGuide.nextIndex(batchIds,batchIndex,active.keys)
        if(next!=batchIndex) {
            batchIndex=next; openedFor=""; openedSlug=""; persistBatch()
        }
        return batchIds.getOrNull(batchIndex)?.let { active[it] }
    }
    private fun startBatch(fresh: Boolean=false) {
        if(watch) { home(); return }
        if(fresh || batchIds.isEmpty() || batchIndex>=batchIds.size) {
            batchIds=store.list().filter(::isPending).asReversed().map { it.id }
            batchIndex=0; openedFor=""; openedSlug=""; persistBatch()
        }
        showBatch()
    }
    private fun showBatch() {
        val e=batchEntry()
        if(e==null) {
            val records=batchIds.mapNotNull { store.get(it) }
            val finished=records.count { it.state==State.DONE || it.state==State.ALREADY }
            val remaining=store.list().count(::isPending)
            batchIds=emptyList(); batchIndex=0; openedFor=""; openedSlug=""; persistBatch()
            screen("batch_done","Aktarım turu bitti","$finished oyun bu turda onaylandı")
            text("$remaining oyun hâlâ bekliyor veya tekrar denenebilir.",16,subtle)
            if(remaining>0) button("Bekleyenleri tekrar aç",true) { startBatch(true) }
            button("Ana ekran") { home() }
            return
        }
        current=e.id
        val destination=destinationFor(e)
        val known=TransferGuide.candidate(e.query)
        val online=if(e.slug.isBlank()) Catalog.games(this,e.query) else emptyList()
        val exact=CatalogApi.exactCandidate(e.query,online)
        val wasOpened=openedFor==e.id
        screen("batch","Toplu aktarım","${batchIndex+1} / ${batchIds.size} · ${e.state.label}")
        text(e.title,23,ink,true)
        text(e.mode.label,16,accent,true)
        text(e.mode.instructions,15,ink)
        if(e.slug.isNotBlank()) text("Eşleştirilen sayfa: ${e.slug}",12,subtle)
        else if(exact!=null) text("Katalog adayı: ${exact.title} · ${exact.description}. Sürümü kontrol et.",13,accent)
        else if(known!=null) text("Doğrulanmış aday: ${known.title} · ${known.year}. Sürümü kontrol et.",13,accent)
        else text("Resmî aramada doğru oyunu seç.",13,subtle)
        val duplicate=destination.slug?.let { slug -> store.list().any {
            it.id!=e.id && it.slug==slug && (it.state==State.DONE || it.state==State.ALREADY)
        } } == true
        if(duplicate) text("Bu bağlantı daha önce onaylanmış. Kaydını kontrol et.",14,warning,true)
        if(online.isNotEmpty() && exact==null && !wasOpened) {
            text("${online.size} çevrimiçi katalog adayı hazır",13,accent,true)
            button("Oyun sürümünü seç",true) { matchScreen(e.id,true) }
            button("Resmî aramayı aç") { openBatch(e,true) }
        } else {
            button(if(wasOpened) "Sayfayı tekrar aç" else if(destination.slug!=null) "Oyun sayfasını aç" else "Backloggd’da ara",!wasOpened) { openBatch(e) }
            if(destination.slug!=null) button("Başka sürüm / arama") { openBatch(e,true) }
        }
        button("Eşleşmeyi düzelt") { matchScreen(e.id,true) }
        button("Oyun bağlantısı ekle") { linkDialog(e.id,fromBatch=true) }
        if(wasOpened) {
            text("Sitede kaydı gerçekten kontrol et. Tarih ve süre bilinmiyorsa boş bırak.",13,subtle)
            if(openedSlug.isNotBlank()) text("Son açılan aday: $openedSlug. Farklı bir oyun seçtiysen bağlantısını ekle.",12,subtle)
            button("Kaydettim ve sıradaki →",true) { finishBatch(e,State.DONE) }
            button("Zaten kayıtlı ve sıradaki →") { finishBatch(e,State.ALREADY) }
        }
        button("Başarısız / sonra tekrar dene") { finishBatch(e,State.FAILED) }
        button("Şimdilik atla") { advanceBatch(false) }
        button("Duraklat") { home() }
    }
    private fun openBatch(e: Entry, search: Boolean=false) {
        val online=Catalog.games(this,e.query)
        if(!search && e.slug.isBlank() && online.isNotEmpty() && CatalogApi.exactCandidate(e.query,online)==null && openedFor!=e.id) {
            matchScreen(e.id,true); return
        }
        val destination=destinationFor(e,search)
        if(openBrowser(destination.url)) {
            openedFor=e.id; openedSlug=destination.slug.orEmpty(); persistBatch()
        }
    }
    private fun finishBatch(e: Entry, state: State) {
        val fresh=store.get(e.id) ?: run { showBatch(); return }
        if(!isPending(fresh)) { showBatch(); return }
        if(state!=State.FAILED && openedFor!=fresh.id) { toast("Önce oyunun sayfasını aç ve kaydını kontrol et."); return }
        if(state==State.FAILED) {
            if(store.change(fresh.id,state=state)) { Sync.kick(this); advanceBatch(false) }
            return
        }
        val slug=openedSlug.takeIf { it.isNotBlank() }
        val duplicate=slug?.let { s -> store.list().firstOrNull { it.id!=fresh.id && it.slug==s } }
        if(state==State.DONE && duplicate!=null && !isPending(duplicate)) {
            toast("Bu oyun zaten onaylanmış. Zaten kayıtlı seçeneğini kullan."); return
        }
        // No network mutation: the action records only the user's explicit confirmation.
        // If search was used without attaching a URL, do not retain an old edition as a false match.
        val newSlug=when { duplicate!=null -> null; slug!=null -> slug; else -> "" }
        if(!store.change(fresh.id,slug=newSlug,state=state)) { toast("Kayıt değiştirilemedi; yeniden kontrol et."); return }
        Sync.kick(this)
        advanceBatch(true)
    }
    private fun advanceBatch(openNext: Boolean) {
        batchIndex=(batchIndex+1).coerceAtMost(batchIds.size)
        openedFor=""; openedSlug=""; persistBatch()
        showBatch()
        // "Kaydettim ve sıradaki" is an explicit request to open the next official page.
        if(openNext && page=="batch") batchEntry()?.let { openBatch(it) }
    }
    private fun catalogScreen() {
        screen("catalog","Çevrimiçi katalog","Wikidata / IGDB")
        text("Oyun adlarını gerçek IGDB kimlikleriyle eşleştirir. Backloggd hesap bilgisi veya çerez kullanmaz.",15,ink)
        text("Etkinleştirirsen bekleyen oyun adları Wikidata'nın herkese açık API'sine gönderilir. Yalnızca internet varken çalışır; sonuçlar cihazda saklanır.",13,subtle)
        text("Adayları doğrulayıp doğru sürümü seçmen gerekir. Bu katalog Backloggd hesabına kayıt yazmaz.",13,subtle)
        button(if(Catalog.enabled(this)) "Kataloğu kapat" else "Kataloğu etkinleştir",true) {
            val enabled=!Catalog.enabled(this)
            Catalog.setEnabled(this,enabled)
            catalogScreen()
        }
        if(Catalog.enabled(this)) button("Bekleyenleri eşleştir") { Catalog.schedule(this); toast("Katalog kuyruğu hazır") }
        button("Geri") { home() }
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
        text("3. Telefonda Toplu Backloggd aktarımı'na dokun. İlk oyun sayfasını aç ve resmi sitede kendi hesabınla giriş yap.",14,ink)
        text("4. Önce mevcut kaydı kontrol et. İzledim → Medium / Watched; oynayıp bitirdim → Played / Completed. Sitede kaydet. WatchLog'a dönüp Kaydettim ve sıradaki'ne bas; diğer oyun otomatik açılır.",14,ink)
        text("WatchLog şifre veya çerez saklamaz. Backloggd’a kendiliğinden yazmaz. Oyunlar cihazında saklanır.",13,subtle)
        if(!watch) button("Backloggd’u aç",true) {
            try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://backloggd.com/"))) }
            catch(_:ActivityNotFoundException){ toast("Tarayıcı bulunamadı") }
        }
        button("Geri") { home() }
    }
}
