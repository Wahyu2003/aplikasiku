package com.skyzn.notihistory.modern

import android.app.PendingIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object OriginalLinks{
    private data class Link(val key:String,val pkg:String,val action:PendingIntent)
    data class Ticket(val key:String,val pkg:String,val action:PendingIntent?,val seq:Long)
    private val links=LinkedHashMap<Long,Link>()
    private val keySeq=LinkedHashMap<String,Long>()
    private val actionSeq=LinkedHashMap<PendingIntent,Long>()
    private var seq=0L
    private val _ids=MutableStateFlow<Set<Long>>(emptySet())
    val ids=_ids.asStateFlow()

    // Invalidate synchronously on notification receipt, before asynchronous storage.
    @Synchronized fun prepare(key:String,pkg:String,action:PendingIntent?):Ticket{
        val s=++seq
        keySeq.remove(key);keySeq[key]=s
        if(action!=null){actionSeq.remove(action);actionSeq[action]=s}
        while(keySeq.size>2048)keySeq.remove(keySeq.keys.first())
        while(actionSeq.size>2048)actionSeq.remove(actionSeq.keys.first())
        links.entries.removeAll{it.value.key==key||(action!=null&&it.value.action==action)}
        _ids.value=links.keys.toSet()
        return Ticket(key,pkg,action,s)
    }
    @Synchronized fun remember(id:Long,ticket:Ticket){
        val action=ticket.action?:return
        if(id<=0||keySeq[ticket.key]!=ticket.seq||actionSeq[action]!=ticket.seq)return
        links[id]=Link(ticket.key,ticket.pkg,action)
        while(links.size>1000)links.remove(links.keys.first())
        _ids.value=links.keys.toSet()
    }
    @Synchronized fun get(id:Long)=links[id]?.action
    @Synchronized fun remove(id:Long){links.remove(id);_ids.value=links.keys.toSet()}
    @Synchronized fun clear(pkg:String?=null){
        keySeq.clear();actionSeq.clear()
        if(pkg==null)links.clear() else links.entries.removeAll{it.value.pkg==pkg}
        _ids.value=links.keys.toSet()
    }
}
