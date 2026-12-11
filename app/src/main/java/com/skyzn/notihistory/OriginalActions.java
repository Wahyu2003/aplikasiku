package com.skyzn.notihistory;

import android.app.PendingIntent;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class OriginalActions {
    private static final int MAX=1000;
    private static final Map<Long,Link> links=new LinkedHashMap<>();
    private static final class Link {
        final String key,pkg;
        final PendingIntent intent;
        Link(String key,String pkg,PendingIntent intent){this.key=key;this.pkg=pkg;this.intent=intent;}
    }
    private OriginalActions(){}
    static synchronized void remember(long id,String key,String pkg,PendingIntent intent){
        // A reused token or notification key may have changed its target.
        // Prefer the newest matching record rather than opening the wrong destination.
        Iterator<Map.Entry<Long,Link>> it=links.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<Long,Link> e=it.next();
            Link l=e.getValue();
            if(e.getKey()==id || l.key.equals(key) || (intent!=null && intent.equals(l.intent)))it.remove();
        }
        if(id<0 || intent==null)return;
        links.put(id,new Link(key,pkg,intent));
        while(links.size()>MAX)links.remove(links.keySet().iterator().next());
    }
    static synchronized PendingIntent get(long id){
        Link l=links.get(id);return l==null?null:l.intent;
    }
    static synchronized void remove(long id){links.remove(id);}
    static synchronized void clear(String pkg){
        if(pkg==null)links.clear();
        else links.entrySet().removeIf(e->pkg.equals(e.getValue().pkg));
    }
}
