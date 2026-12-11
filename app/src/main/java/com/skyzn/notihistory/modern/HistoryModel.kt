package com.skyzn.notihistory.modern

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject

data class Filter(val pkg:String?=null,val q:String="",val since:Long=0,val until:Long=Long.MAX_VALUE,val favorites:Boolean=false,val limit:Int=100,val offset:Int=0)
class HistoryModel(app:Application):AndroidViewModel(app){
    private val db=HistoryDatabase.get(app)
    private val dao=db.history()
    private val store=SettingsStore(app)
    val settings=store.flow.stateIn(viewModelScope,SharingStarted.Eagerly,Preferences())
    val filter=MutableStateFlow(Filter())
    val selected=MutableStateFlow<Long?>(null)
    val notice=MutableStateFlow<String?>(null)
    val groups=dao.groups().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    @OptIn(ExperimentalCoroutinesApi::class)
    val records=filter.flatMapLatest{f->dao.records(f.pkg,f.favorites,f.since,f.until,f.q,f.limit+1,f.offset).map{f to it}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),Filter() to emptyList<Record>())
    @OptIn(ExperimentalCoroutinesApi::class)
    val detail=selected.flatMapLatest{if(it==null)flowOf(null) else dao.detail(it)}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val picture=selected.flatMapLatest{if(it==null)flowOf(null) else dao.pictureFor(it).map{bytes->it to bytes}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
    fun change(f:Filter){filter.value=f.copy(limit=100,offset=0)}
    fun page(delta:Int){filter.value=filter.value.let{it.copy(offset=(it.offset+delta*it.limit).coerceAtLeast(0))}}
    private fun job(block:suspend ()->Unit){viewModelScope.launch{
        try{block()}catch(e:CancellationException){throw e}catch(_:Exception){notice.value="Operasi gagal. Data tidak dapat diproses."}
    }}
    fun favorite(r:Record)=job{dao.favorite(r.id,!r.favorite)}
    fun delete(id:Long)=job{dao.delete(id);OriginalLinks.remove(id);selected.value=null}
    fun clear(pkg:String?)=job{CaptureGate.mutate{dao.clear(pkg);OriginalLinks.clear(pkg)};selected.value=null}
    fun paused(v:Boolean)=job{CaptureGate.mutate{store.set(SettingsStore.PAUSED,v);if(v)OriginalLinks.clear()}}
    fun block(pkg:String,v:Boolean)=job{CaptureGate.mutate{store.block(pkg,v);if(v)OriginalLinks.clear(pkg)}}
    fun days(v:Int)=job{store.set(SettingsStore.DAYS,v);if(v>0)dao.prune(System.currentTimeMillis()-v*86400000L)}
    fun theme(v:String)=job{store.set(SettingsStore.THEME,v)}
    fun lock(v:Boolean)=job{store.set(SettingsStore.LOCKED,v)}
    fun ongoing(v:Boolean)=job{CaptureGate.mutate{store.set(SettingsStore.ONGOING,v)}}
    fun export(uri:Uri)=job{
        withContext(Dispatchers.IO){
            val output=java.io.ByteArrayOutputStream()
            fun append(value:String){
                val bytes=value.toByteArray(Charsets.UTF_8)
                require(output.size()+bytes.size<=20*1024*1024)
                output.write(bytes)
            }
            append("{\"version\":1,\"records\":[")
            var after=0L;var count=0
            db.withTransaction{
                while(true){
                    val batch=dao.exportBatch(after,100)
                    if(batch.isEmpty())break
                    batch.forEach{r->
                        require(count<50000)
                        if(count++>0)append(",")
                        append(JSONObject().put("pkg",r.pkg).put("label",r.label).put("title",r.title).put("body",r.body).put("posted",r.posted).put("captured",r.captured).put("favorite",r.favorite).toString())
                        after=r.id
                    }
                }
            }
            append("]}")
            getApplication<Application>().contentResolver.openOutputStream(uri,"wt")!!.use{output.writeTo(it)}
        };notice.value="Ekspor selesai. File berisi teks pribadi tanpa enkripsi."
    }
    fun importBackup(uri:Uri)=job{
        withContext(Dispatchers.IO){
            val resolver=getApplication<Application>().contentResolver
            val bytes=resolver.openInputStream(uri)!!.use{input->
                val out=java.io.ByteArrayOutputStream()
                val buffer=ByteArray(8192)
                while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=20*1024*1024);out.write(buffer,0,n)}
                out.toByteArray()
            }
            val obj=JSONObject(bytes.toString(Charsets.UTF_8));require(obj.getInt("version")==1)
            val arr=obj.getJSONArray("records");require(arr.length()<=50000)
            val records=(0 until arr.length()).map{i->
                val r=arr.getJSONObject(i);val pkg=r.getString("pkg");require(pkg.length in 1..255)
                Record(pkg=pkg,label=r.getString("label").take(512),nkey="import:"+java.util.UUID.randomUUID(),title=r.getString("title").take(4096),body=r.getString("body").take(32768),posted=r.getLong("posted").coerceIn(0,System.currentTimeMillis()),captured=r.optLong("captured",r.optLong("posted")).coerceIn(0,System.currentTimeMillis()),favorite=r.optBoolean("favorite"))
            }.sortedBy{it.captured}
            db.withTransaction{records.chunked(500).forEach{dao.insertAll(it)}}
        };notice.value="Impor selesai. Tautan asli tidak dipulihkan dari cadangan."
    }
}
