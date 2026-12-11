package com.skyzn.notihistory.modern

import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import java.util.Calendar

class ModernActivity:FragmentActivity(){
    private val vm:HistoryModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var permission by mutableStateOf(false)
    private val authenticators=BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private val exportFile=registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")){it?.let(vm::export)}
    private val importFile=registerForActivityResult(ActivityResultContracts.OpenDocument()){it?.let(vm::importBackup)}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        RetentionWorker.schedule(this)
        setContent{
            val preferences by produceState<Preferences?>(null){SettingsStore(this@ModernActivity).flow.collect{value=it}}
            val p=preferences
            val dark=when(p?.theme){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
            MaterialTheme(colorScheme=if(dark)darkColorScheme(primary=Color(0xff91d4dc)) else lightColorScheme(primary=Color(0xff17616b))){
                Surface(Modifier.fillMaxSize()){
                    if(p==null)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                    else if(p.locked&&!unlocked)Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Text("Riwayat terkunci",style=MaterialTheme.typography.headlineSmall)
                        Button(onClick={authenticate{unlocked=true}}){Text("Buka kunci")}
                    }else Screen(p)
                }
            }
        }
    }
    override fun onResume(){super.onResume();permission=hasAccess()}
    override fun onStop(){unlocked=false;super.onStop()}
    private fun hasAccess():Boolean{
        val component=ComponentName(this,com.skyzn.notihistory.HistoryListener::class.java)
        if(Build.VERSION.SDK_INT>=27)return (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).isNotificationListenerAccessGranted(component)
        return Settings.Secure.getString(contentResolver,"enabled_notification_listeners").orEmpty().split(":").any{ComponentName.unflattenFromString(it)==component}
    }
    private fun authenticate(success:()->Unit){
        if(BiometricManager.from(this).canAuthenticate(authenticators)!=BiometricManager.BIOMETRIC_SUCCESS){
            android.widget.Toast.makeText(this,"Atur PIN atau biometrik pada perangkat terlebih dahulu.",android.widget.Toast.LENGTH_LONG).show();return
        }
        val prompt=BiometricPrompt(this,ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){super.onAuthenticationSucceeded(result);success()}
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Buka riwayat notifikasi").setAllowedAuthenticators(authenticators).build())
    }
    private fun openOriginal(id:Long){
        val action=if(hasAccess())OriginalLinks.get(id) else null
        if(action==null){vm.notice.value="Tujuan asli tidak tersedia.";return}
        try{
            if(Build.VERSION.SDK_INT>=34){
                val options=ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                action.send(this,0,null,null,null,null,options.toBundle())
            }else action.send()
        }catch(_:PendingIntent.CanceledException){OriginalLinks.remove(id);vm.notice.value="Tindakan asli sudah kedaluwarsa."}
        catch(_:SecurityException){OriginalLinks.remove(id);vm.notice.value="Android atau aplikasi asal membatasi tujuan ini."}
    }
    private fun copy(r:Record){
        val clip=ClipData.newPlainText("Notifikasi",listOf(r.title,r.body).joinToString("\n"))
        if(Build.VERSION.SDK_INT>=33)clip.description.extras=android.os.PersistableBundle().apply{putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true)}
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip);vm.notice.value="Isi disalin."
    }
    private fun dayStart(offset:Int):Long=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0);add(Calendar.DAY_OF_YEAR,offset)}.timeInMillis
    private fun pickDate(chosen:(Long,Long)->Unit){
        val now=Calendar.getInstance()
        android.app.DatePickerDialog(this,{_,year,month,day->
            val c=Calendar.getInstance().apply{clear();set(year,month,day)}
            val start=c.timeInMillis;c.add(Calendar.DAY_OF_YEAR,1);chosen(start,c.timeInMillis)
        },now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH)).show()
    }
    private fun fmt(time:Long)=DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(time))
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun Screen(p:Preferences){
        var tab by rememberSaveable{mutableIntStateOf(1)}
        var confirm by remember{mutableStateOf<Pair<String,()->Unit>?>(null)}
        val f by vm.filter.collectAsStateWithLifecycle()
        val groups by vm.groups.collectAsStateWithLifecycle()
        val installed=remember{runCatching{packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).associate{it.activityInfo.packageName to it.loadLabel(packageManager).toString()}.filterKeys{it!=packageName}}.getOrDefault(emptyMap())}
        val result by vm.records.collectAsStateWithLifecycle()
        val records=if(result.first==f)result.second else emptyList()
        val visibleRecords=records.take(f.limit)
        val selected by vm.selected.collectAsStateWithLifecycle()
        val detail by vm.detail.collectAsStateWithLifecycle()
        val picture by vm.picture.collectAsStateWithLifecycle()
        val missed by ListenerStatus.missed.collectAsStateWithLifecycle()
        val links by OriginalLinks.ids.collectAsStateWithLifecycle()
        val connected by ListenerStatus.connected.collectAsStateWithLifecycle()
        val notice by vm.notice.collectAsStateWithLifecycle()
        val snackbar=remember{SnackbarHostState()}
        LaunchedEffect(notice){notice?.let{snackbar.showSnackbar(it);vm.notice.value=null}}
        BackHandler(selected!=null||f.pkg!=null){if(selected!=null)vm.selected.value=null else vm.change(Filter())}
        Scaffold(
            topBar={TopAppBar(title={Text(if(selected!=null)"Detail notifikasi" else if(f.pkg!=null)groups.find{it.pkg==f.pkg}?.label?:f.pkg!! else "Riwayat Notifikasi")},
                navigationIcon={if(selected!=null||f.pkg!=null)TextButton(onClick={if(selected!=null)vm.selected.value=null else vm.change(Filter())}){Text("‹ Kembali")}})},
            bottomBar={if(selected==null)NavigationBar{
                listOf("Riwayat","Aplikasi","Pengaturan").forEachIndexed{i,label->
                    NavigationBarItem(selected=tab==i,onClick={tab=i;vm.change(Filter());vm.selected.value=null},icon={Text(listOf("◷","▦","⚙")[i],style=MaterialTheme.typography.titleLarge)},label={Text(label)})
                }
            }},
            snackbarHost={SnackbarHost(snackbar)}
        ){padding->
            if(selected!=null){
                val r=detail?.takeIf{it.id==selected}
                Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    if(r==null)Text("Memuat detail atau data sudah dihapus.")
                    else{
                        ElevatedCard{Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                            Text(r.label,color=MaterialTheme.colorScheme.primary)
                            Text(fmt(r.captured),style=MaterialTheme.typography.bodySmall)
                            HorizontalDivider()
                            Text(r.title.ifBlank{"Notifikasi"},style=MaterialTheme.typography.headlineSmall)
                            androidx.compose.foundation.text.selection.SelectionContainer{Text(r.body.ifBlank{"Isi tidak tersedia."})}
                            val bitmap=remember(picture,r.id){picture?.takeIf{it.first==r.id}?.second?.let{android.graphics.BitmapFactory.decodeByteArray(it,0,it.size)}}
                            bitmap?.let{Image(it.asImageBitmap(),contentDescription="Pratinjau gambar notifikasi",modifier=Modifier.fillMaxWidth())}
                        }}
                        if(permission&&r.id in links)Button(onClick={openOriginal(r.id)},modifier=Modifier.fillMaxWidth()){Text("Buka tujuan asli ↗")}
                        else Text("Tujuan asli tidak tersedia; salinan isi tetap tersimpan.",style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick={copy(r)},modifier=Modifier.fillMaxWidth()){Text("Salin isi")}
                        OutlinedButton(onClick={vm.favorite(r)},modifier=Modifier.fillMaxWidth()){Text(if(r.favorite)"Hapus favorit" else "Tandai favorit")}
                        OutlinedButton(onClick={confirm="Hapus notifikasi ini?" to {vm.delete(r.id)}},modifier=Modifier.fillMaxWidth()){Text("Hapus")}
                    }
                }
            }else if(tab==2){
                LazyColumn(Modifier.padding(padding).fillMaxSize().imePadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=12.dp)){
                    item{Text("Pencatatan",style=MaterialTheme.typography.titleLarge);Text(if(!permission)"Izin belum diberikan" else if(!connected)"Layanan belum tersambung" else if(p.paused)"Pencatatan dijeda" else "Layanan tersambung");Button(onClick={startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Kelola akses notifikasi")}}
                    item{if(missed>0)Text("Ada $missed kejadian gagal dicatat pada sesi ini.",color=MaterialTheme.colorScheme.error)}
                    item{Toggle("Jeda pencatatan",p.paused,vm::paused);Toggle("Catat notifikasi ongoing",p.ongoing,vm::ongoing)}
                    item{Text("Aplikasi yang dikecualikan",style=MaterialTheme.typography.titleMedium);Text("Pilih aplikasi yang terpasang atau sudah tercatat, atau masukkan nama paket.");var manual by rememberSaveable{mutableStateOf("")};OutlinedTextField(manual,{manual=it},label={Text("Nama paket")},singleLine=true);TextButton(onClick={if(manual.isNotBlank()){vm.block(manual.trim(),true);manual=""}}){Text("Kecualikan")}}
                    items((groups.map{it.pkg}+p.blocked+installed.keys).distinct().sortedBy{pkg->installed[pkg]?:groups.find{it.pkg==pkg}?.label?:pkg},key={it}){pkg->Toggle(installed[pkg]?:groups.find{it.pkg==pkg}?.label?:pkg,pkg in p.blocked){vm.block(pkg,it)}}
                    item{HorizontalDivider();Text("Retensi otomatis (favorit dipertahankan)");Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(0,7,30,90).forEach{days->FilterChip(p.days==days,{vm.days(days)},{Text(if(days==0)"Selamanya" else "$days hari")})}}}
                    item{Text("Tema");Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("system" to "Sistem","light" to "Terang","dark" to "Gelap").forEach{(key,label)->FilterChip(p.theme==key,{vm.theme(key)},{Text(label)})}}}
                    item{Toggle("Kunci biometrik / PIN",p.locked){v->authenticate{unlocked=true;vm.lock(v)}};Text("Tampilan dilindungi dari tangkapan layar. Cadangan teks tidak dienkripsi; gambar tidak disertakan.",style=MaterialTheme.typography.bodySmall)}
                    item{OutlinedButton(onClick={confirm="Ekspor teks pribadi tanpa enkripsi?" to {exportFile.launch("riwayat-notifikasi.json")}}){Text("Ekspor JSON")};OutlinedButton(onClick={confirm="Impor menambahkan salinan baru; duplikasi mungkin terjadi. Lanjutkan?" to {importFile.launch(arrayOf("application/json","text/plain"))}}){Text("Impor JSON")}}
                    item{OutlinedButton(onClick={confirm="Hapus seluruh riwayat, termasuk favorit?" to {vm.clear(null)}}){Text("Hapus seluruh riwayat")}}
                }
            }else{
                Column(Modifier.padding(padding).fillMaxSize().padding(horizontal=16.dp)){
                    if(!permission||!connected||p.paused){Card(Modifier.fillMaxWidth().padding(vertical=8.dp)){Column(Modifier.padding(12.dp)){
                        Text(if(!permission)"Aktifkan akses notifikasi" else if(p.paused)"Pencatatan dijeda" else "Layanan belum terhubung")
                        if(!permission||!connected)TextButton(onClick={startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Kelola akses")}else TextButton(onClick={vm.paused(false)}){Text("Lanjutkan")}
                    }}}
                    OutlinedTextField(f.q,{vm.change(f.copy(q=it,limit=100))},label={Text("Cari notifikasi")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    if(tab==1&&f.pkg==null&&f.q.isBlank()){
                        Text("Aplikasi · terbaru dahulu",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.titleMedium)
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=16.dp)){
                            if(groups.isEmpty())item{Text("Belum ada riwayat.")}
                            items(groups,key={it.pkg}){g->ElevatedCard(onClick={vm.change(Filter(pkg=g.pkg))},modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                                AppIcon(g.pkg);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(g.label,style=MaterialTheme.typography.titleMedium);Text("${g.total} notifikasi · ${fmt(g.captured)}",style=MaterialTheme.typography.bodySmall)};Text("›")
                            }}}
                        }
                    }else{
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            FilterChip(f.since==0L,{vm.change(f.copy(since=0,until=Long.MAX_VALUE,limit=100))},{Text("Semua")})
                            FilterChip(f.since==dayStart(0),{vm.change(f.copy(since=dayStart(0),until=dayStart(1),limit=100))},{Text("Hari ini")})
                            FilterChip(f.since==dayStart(-1),{vm.change(f.copy(since=dayStart(-1),until=dayStart(0),limit=100))},{Text("Kemarin")})
                            FilterChip(false,{pickDate{start,end->vm.change(f.copy(since=start,until=end,limit=100))}},{Text("Pilih tanggal")})
                            FilterChip(f.favorites,{vm.change(f.copy(favorites=!f.favorites,limit=100))},{Text("Favorit")})
                            FilterChip(f.since==dayStart(-6),{vm.change(f.copy(since=dayStart(-6),until=dayStart(1),limit=100))},{Text("7 hari")})
                        }
                        val listState=rememberLazyListState()
                        LaunchedEffect(f){listState.scrollToItem(0)}
                        LazyColumn(state=listState,verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=8.dp)){
                            if(records.isEmpty())item{Text("Tidak ada riwayat yang cocok.")}
                            items(visibleRecords,key={it.id}){r->ElevatedCard(onClick={vm.selected.value=r.id},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                Row(verticalAlignment=Alignment.CenterVertically){AppIcon(r.pkg);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(r.label,style=MaterialTheme.typography.labelLarge);Text(fmt(r.posted),style=MaterialTheme.typography.bodySmall)};TextButton(onClick={vm.favorite(r)}){Text(if(r.favorite)"★" else "☆")}}
                                Text(r.title.ifBlank{"Notifikasi"},style=MaterialTheme.typography.titleMedium)
                                Text(r.body.ifBlank{"Isi tidak tersedia"},maxLines=3,overflow=TextOverflow.Ellipsis)
                                if(permission&&r.id in links)TextButton(onClick={openOriginal(r.id)}){Text("Buka tujuan asli ↗")}
                            }}}
                            item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                                TextButton(onClick={vm.page(-1)},enabled=f.offset>0){Text("‹ Sebelumnya")}
                                Text("Hal. ${f.offset/f.limit+1}")
                                TextButton(onClick={vm.page(1)},enabled=records.size>f.limit){Text("Berikutnya ›")}
                            }}
                            if(f.pkg!=null)item{TextButton(onClick={confirm="Hapus semua riwayat aplikasi ini?" to {vm.clear(f.pkg)}}){Text("Hapus riwayat aplikasi")}}
                        }
                    }
                }
            }
        }
        confirm?.let{(message,action)->AlertDialog(onDismissRequest={confirm=null},title={Text("Konfirmasi")},text={Text(message)},confirmButton={TextButton(onClick={confirm=null;action()}){Text("Lanjutkan")}},dismissButton={TextButton(onClick={confirm=null}){Text("Batal")}})}
    }
    @Composable private fun Toggle(label:String,value:Boolean,onChange:(Boolean)->Unit){
        Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(value,onChange)}
    }
    @Composable private fun AppIcon(pkg:String){
        val bitmap=remember(pkg){runCatching{
            val d=packageManager.getApplicationIcon(pkg)
            val b=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);d.setBounds(0,0,64,64);d.draw(android.graphics.Canvas(b));b
        }.getOrNull()}
        if(bitmap!=null)Image(bitmap=bitmap.asImageBitmap(),contentDescription=null,modifier=Modifier.size(36.dp))
        else Box(Modifier.size(36.dp),contentAlignment=Alignment.Center){Text("▣")}
    }
}
