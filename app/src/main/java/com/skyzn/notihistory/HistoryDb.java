package com.skyzn.notihistory;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class HistoryDb extends SQLiteOpenHelper {
    private static HistoryDb instance;
    static synchronized HistoryDb get(Context context) {
        if (instance == null) instance = new HistoryDb(context.getApplicationContext());
        return instance;
    }
    private HistoryDb(Context context) { super(context, "history.db", null, 1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, pkg TEXT NOT NULL, label TEXT NOT NULL, nkey TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, posted INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX history_pkg ON history(pkg,posted DESC,id DESC)");
        db.execSQL("CREATE INDEX history_key ON history(nkey,id DESC)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}
    static final class Group {
        String pkg,label; int count; long time;
        Group(String p,String l,int c,long t){pkg=p;label=l;count=c;time=t;}
    }
    static final class Entry {
        long id,time; String pkg,label,title,body;
        Entry(Cursor c){id=c.getLong(0);pkg=c.getString(1);label=c.getString(2);title=c.getString(3);body=c.getString(4);time=c.getLong(5);}
    }
    synchronized long save(String pkg,String label,String key,String title,String body,long time) {
        SQLiteDatabase db=getWritableDatabase();
        try(Cursor c=db.rawQuery("SELECT title,body,posted,id FROM history WHERE nkey=? ORDER BY id DESC LIMIT 1",new String[]{key})){
            if(c.moveToFirst() && title.equals(c.getString(0)) && body.equals(c.getString(1)) && time==c.getLong(2)) return c.getLong(3);
        }
        ContentValues v=new ContentValues();v.put("pkg",pkg);v.put("label",label);v.put("nkey",key);
        v.put("title",title);v.put("body",body);v.put("posted",time);
        return db.insert("history",null,v);
    }
    synchronized long matchingLatest(String key,String title,String body,long time) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,body,posted FROM history WHERE nkey=? ORDER BY id DESC LIMIT 1",new String[]{key})){
            if(c.moveToFirst() && title.equals(c.getString(1)) && body.equals(c.getString(2)) && time==c.getLong(3)) return c.getLong(0);
        }
        return -1;
    }
    synchronized List<Group> groups() {
        List<Group> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT h.pkg,h.label,g.total,h.posted FROM history h JOIN (SELECT pkg,COUNT(*) AS total,MAX(id) AS newest FROM history GROUP BY pkg) g ON h.id=g.newest ORDER BY h.id DESC",null)){
            while(c.moveToNext())out.add(new Group(c.getString(0),c.getString(1),c.getInt(2),c.getLong(3)));
        }
        return out;
    }
    synchronized List<Entry> entries(String pkg,int limit) {
        List<Entry> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,pkg,label,title,body,posted FROM history WHERE pkg=? ORDER BY id DESC LIMIT ?",new String[]{pkg,Integer.toString(limit)})){
            while(c.moveToNext())out.add(new Entry(c));
        }
        return out;
    }
    synchronized Entry entry(long id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,pkg,label,title,body,posted FROM history WHERE id=?",new String[]{Long.toString(id)})){
            return c.moveToFirst()?new Entry(c):null;
        }
    }
    synchronized void deleteEntry(long id){getWritableDatabase().delete("history","id=?",new String[]{Long.toString(id)});}
    synchronized void clear(String pkg){getWritableDatabase().delete("history",pkg==null?null:"pkg=?",pkg==null?null:new String[]{pkg});}
}
