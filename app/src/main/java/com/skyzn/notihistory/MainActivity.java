package com.skyzn.notihistory;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int BG=0xfff2f5f5, INK=0xff18333b, MUTED=0xff586b72, ACCENT=0xff17616b;
    private HistoryDb db;
    private LinearLayout root, content;
    private ScrollView scroll;
    private String pkg, label;
    private long selected=-1;
    private int limit=100;
    private boolean registered=false;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){render(true);}
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        db=HistoryDb.get(this);
        getWindow().setStatusBarColor(ACCENT);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if(state!=null){pkg=state.getString("pkg");label=state.getString("label");selected=state.getLong("selected",-1);limit=state.getInt("limit",100);}
        render(false);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("pkg",pkg);b.putString("label",label);b.putLong("selected",selected);b.putInt("limit",limit);
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter f=new IntentFilter(HistoryListener.CHANGED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
        registered=true;
    }
    @Override protected void onResume(){super.onResume();render(true);}
    @Override protected void onStop(){if(registered){unregisterReceiver(receiver);registered=false;}super.onStop();}
    @Override public void onBackPressed(){
        if(selected>=0){selected=-1;render(false);}
        else if(pkg!=null){pkg=null;label=null;limit=100;render(false);}
        else super.onBackPressed();
    }
    private boolean allowed(){
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        ComponentName component=new ComponentName(this,HistoryListener.class);
        if(Build.VERSION.SDK_INT>=27)return nm.isNotificationListenerAccessGranted(component);
        String enabled=Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners");
        if(enabled!=null)for(String s:enabled.split(":"))if(component.equals(ComponentName.unflattenFromString(s)))return true;
        return false;
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setLineSpacing(dp(2),1f);return t;
    }
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout parent,View v,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    private void button(LinearLayout parent,String title,Runnable action,boolean primary){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(primary?Color.WHITE:ACCENT);
        b.setBackground(shape(primary?ACCENT:0xffe2eeee,12));b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());add(parent,b,12);
    }
    private LinearLayout card(){
        LinearLayout l=column();l.setBackground(shape(Color.WHITE,16));l.setPadding(dp(16),dp(14),dp(16),dp(14));return l;
    }
    private void clickable(LinearLayout l,Runnable action){
        l.setClickable(true);l.setFocusable(true);
        android.util.TypedValue a=new android.util.TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackground,a,true))l.setForeground(getDrawable(a.resourceId));
        l.setOnClickListener(v->action.run());
    }
    private String date(long time){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(time));}
    private void render(boolean keepScroll){
        int y=keepScroll&&scroll!=null?scroll.getScrollY():0;
        root=column();root.setBackgroundColor(BG);
        LinearLayout head=column();head.setBackgroundColor(ACCENT);head.setPadding(dp(20),dp(14),dp(20),dp(20));
        if(pkg!=null){
            TextView back=text("‹  Kembali",16,Color.WHITE,true);back.setMinHeight(dp(42));back.setGravity(Gravity.CENTER_VERTICAL);
            back.setOnClickListener(v->onBackPressed());add(head,back,0);
        }
        add(head,text(selected>=0?"Detail notifikasi":pkg==null?"Riwayat notifikasi":label,26,Color.WHITE,true),0);
        add(head,text(selected>=0?"Salinan notifikasi tersimpan":pkg==null?"Semua notifikasi dalam satu tempat":"Riwayat dari aplikasi ini",14,0xffd7eeef,false),5);
        root.addView(head,new LinearLayout.LayoutParams(-1,-2));
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=column();content.setPadding(dp(16),dp(16),dp(16),dp(24));
        scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        if(selected>=0)showDetail();else if(pkg!=null)showEntries();else showGroups();
        if(keepScroll){final ScrollView s=scroll;s.post(()->s.scrollTo(0,y));}
    }
    private void showGroups(){
        boolean access=allowed();
        LinearLayout status=card();
        add(status,text(access?"Pencatatan diizinkan":"Akses notifikasi belum aktif",16,INK,true),0);
        add(status,text(access?"Notifikasi baru disimpan secara lokal saat layanan Android aktif.":"Izinkan akses agar aplikasi dapat menyimpan notifikasi baru. Data tidak dikirim ke internet.",14,MUTED,false),6);
        button(status,access?"Kelola akses":"Aktifkan akses",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),!access);
        add(content,status,0);
        List<HistoryDb.Group> groups=db.groups();
        add(content,text("Aplikasi  •  "+groups.size(),18,INK,true),24);
        add(content,text("Diurutkan berdasarkan notifikasi terbaru",13,MUTED,false),6);
        if(groups.isEmpty()){
            LinearLayout empty=card();
            add(empty,text("Belum ada riwayat",17,INK,true),0);
            add(empty,text("Notifikasi yang diterima setelah akses diaktifkan akan muncul di sini.",14,MUTED,false),6);
            add(content,empty,12);return;
        }
        for(HistoryDb.Group g:groups){
            LinearLayout item=card();
            LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon=new ImageView(this);
            try{icon.setImageDrawable(getPackageManager().getApplicationIcon(g.pkg));}
            catch(Exception e){icon.setImageResource(R.drawable.ic_history);}
            line.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(42)));
            LinearLayout info=column();LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.leftMargin=dp(12);line.addView(info,ip);
            add(info,text(g.label,17,INK,true),0);add(info,text(g.count+" notifikasi",14,MUTED,false),4);
            line.addView(text("›",24,ACCENT,true));add(item,line,0);
            add(item,text("Terakhir: "+date(g.time),12,MUTED,false),10);
            clickable(item,()->{pkg=g.pkg;label=g.label;limit=100;render(false);});add(content,item,10);
        }
        button(content,"Hapus seluruh riwayat",()->confirmClear(null),false);
    }
    private void showEntries(){
        List<HistoryDb.Entry> entries=db.entries(pkg,limit+1);
        int shown=Math.min(limit,entries.size());
        add(content,text("Terbaru dahulu",14,MUTED,true),0);
        if(shown==0)add(content,text("Tidak ada notifikasi tersimpan.",16,MUTED,false),16);
        for(int i=0;i<shown;i++){
            HistoryDb.Entry e=entries.get(i);
            LinearLayout item=card();
            add(item,text(date(e.time),12,MUTED,false),0);
            add(item,text(e.title.isEmpty()?"Notifikasi":e.title,17,INK,true),6);
            TextView preview=text(e.body.isEmpty()?"Isi tidak tersedia":e.body,14,MUTED,false);
            preview.setMaxLines(3);preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
            add(item,preview,5);add(item,text("Lihat detail  ›",13,ACCENT,true),10);
            clickable(item,()->{selected=e.id;render(false);});
            if(allowed() && OriginalActions.get(e.id)!=null)button(item,"Buka tujuan asli ↗",()->openOriginal(e.id),false);
            add(content,item,10);
        }
        if(entries.size()>limit)button(content,"Muat lebih banyak",()->{limit+=100;render(true);},true);
        if(shown>0)button(content,"Hapus riwayat aplikasi ini",()->confirmClear(pkg),false);
    }
    private void showDetail(){
        HistoryDb.Entry e=db.entry(selected);
        if(e==null){selected=-1;render(false);return;}
        LinearLayout item=card();
        add(item,text(e.label,16,ACCENT,true),0);add(item,text(e.pkg,12,MUTED,false),4);
        add(item,text(date(e.time),13,MUTED,false),8);
        TextView title=text(e.title.isEmpty()?"Notifikasi":e.title,22,INK,true);title.setTextIsSelectable(true);add(item,title,20);
        TextView body=text(e.body.isEmpty()?"Isi tidak tersedia atau disembunyikan oleh aplikasi asal / Android.":e.body,16,INK,false);
        body.setTextIsSelectable(true);add(item,body,12);add(content,item,0);
        if(allowed() && OriginalActions.get(e.id)!=null){
            button(content,"Buka tujuan asli ↗",()->openOriginal(e.id),true);
            add(content,text("Menggunakan tindakan klik dari notifikasi asli, jika masih berlaku.",13,MUTED,false),8);
        }else{
            add(content,text("Tujuan asli tidak tersedia. Salinan isi notifikasi tetap dapat dibaca.",14,MUTED,false),12);
        }
        button(content,"Hapus notifikasi ini",()->new AlertDialog.Builder(this).setTitle("Hapus notifikasi?")
            .setMessage("Salinan lokal ini akan dihapus.").setNegativeButton("Batal",null)
            .setPositiveButton("Hapus",(d,w)->{db.deleteEntry(e.id);OriginalActions.remove(e.id);selected=-1;render(false);}).show(),false);
        add(content,text("Ini adalah salinan riwayat, bukan notifikasi aktif. Isi yang sudah disimpan tetap dapat dibaca setelah notifikasi asal hilang.",13,MUTED,false),18);
    }
    private void openOriginal(long id){
        PendingIntent action=allowed()?OriginalActions.get(id):null;
        if(action==null){showUnavailable();return;}
        try{
            if(Build.VERSION.SDK_INT>=34){
                ActivityOptions options=ActivityOptions.makeBasic();
                options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                action.send(this,0,null,null,null,null,options.toBundle());
            }else action.send();
        }catch(PendingIntent.CanceledException | SecurityException ex){
            OriginalActions.remove(id);showUnavailable();
        }
    }
    private void showUnavailable(){
        render(true);
        new AlertDialog.Builder(this).setTitle("Tujuan asli tidak tersedia")
            .setMessage("Aplikasi asal atau Android tidak lagi mengizinkan tindakan ini. Isi riwayat tetap tersimpan.")
            .setPositiveButton("OK",null).show();
    }
    private void confirmClear(String target){
        new AlertDialog.Builder(this).setTitle("Hapus riwayat?")
            .setMessage("Riwayat yang dihapus tidak dapat dikembalikan. Notifikasi baru tetap akan disimpan jika akses aktif.")
            .setNegativeButton("Batal",null).setPositiveButton("Hapus",(d,w)->{db.clear(target);OriginalActions.clear(target);selected=-1;render(false);}).show();
    }
}
