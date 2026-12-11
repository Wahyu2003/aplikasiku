package com.skyzn.notihistory.modern

import android.app.PendingIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object OriginalLinks{
    private data class Link(val key:String,val pkg:String,val action:PendingIntent)
    private val links=LinkedHashMap<Long,Link>()
    private val _ids=MutableStateFlow<Set<Long>>(emptySet())
    val ids=_ids.asStateFlow()
    @Synchronized fun remember(id:Long,key:String,pkg:String,action:PendingIntent?){
        links.entries.removeAll{it.key==id||it.value.key==key||(action!=null&&it.value.action==action)}
        if(id>0&&action!=null)links[id]=Link(key,pkg,action)
        while(links.size>1000)links.remove(links.keys.first())
        _ids.value=links.keys.toSet()
    }
    @Synchronized fun get(id:Long)=links[id]?.action
    @Synchronized fun remove(id:Long){links.remove(id);_ids.value=links.keys.toSet()}
    @Synchronized fun clear(pkg:String?=null){if(pkg==null)links.clear() else links.entries.removeAll{it.value.pkg==pkg};_ids.value=links.keys.toSet()}
}
