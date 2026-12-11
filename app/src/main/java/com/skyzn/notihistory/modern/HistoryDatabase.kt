package com.skyzn.notihistory.modern

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName="history",indices=[Index(value=["pkg","captured","id"]),Index(value=["captured","id"]),Index(value=["nkey","id"])])
data class Record(@PrimaryKey(autoGenerate=true) val id:Long=0,val pkg:String,val label:String,val nkey:String,val title:String,val body:String,val posted:Long,val captured:Long=posted,val favorite:Boolean=false)
@Entity(tableName="pictures",foreignKeys=[ForeignKey(entity=Record::class,parentColumns=["id"],childColumns=["recordId"],onDelete=ForeignKey.CASCADE)])
data class Picture(@PrimaryKey val recordId:Long,val jpeg:ByteArray)
data class AppGroup(val pkg:String,val label:String,val total:Int,val posted:Long,val captured:Long)
@Dao interface HistoryDao {
    @Query("SELECT * FROM history WHERE (:pkg IS NULL OR pkg=:pkg) AND (:favorites=0 OR favorite=1) AND captured>=:since AND captured<:until AND (:q='' OR instr(lower(title),lower(:q))>0 OR instr(lower(body),lower(:q))>0 OR instr(lower(label),lower(:q))>0) ORDER BY captured DESC,id DESC LIMIT :limit OFFSET :offset")
    fun records(pkg:String?,favorites:Boolean,since:Long,until:Long,q:String,limit:Int,offset:Int=0):Flow<List<Record>>
    @Query("SELECT h.pkg,h.label,g.total,h.posted,h.captured FROM (SELECT pkg,COUNT(*) AS total FROM history GROUP BY pkg) g JOIN history h ON h.id=(SELECT id FROM history WHERE pkg=g.pkg ORDER BY captured DESC,id DESC LIMIT 1) ORDER BY h.captured DESC,h.id DESC")
    fun groups():Flow<List<AppGroup>>
    @Query("SELECT * FROM history WHERE id=:id") fun detail(id:Long):Flow<Record?>
    @Query("SELECT * FROM history WHERE nkey=:key ORDER BY id DESC LIMIT 1") suspend fun latest(key:String):Record?
    @Insert suspend fun insert(r:Record):Long
    @Insert suspend fun insertAll(r:List<Record>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun picture(p:Picture)
    @Query("SELECT jpeg FROM pictures WHERE recordId=:id") fun pictureFor(id:Long):Flow<ByteArray?>
    @Query("UPDATE history SET favorite=:favorite WHERE id=:id") suspend fun favorite(id:Long,favorite:Boolean)
    @Query("DELETE FROM history WHERE id=:id") suspend fun delete(id:Long)
    @Query("DELETE FROM history WHERE (:pkg IS NULL OR pkg=:pkg)") suspend fun clear(pkg:String?)
    @Query("DELETE FROM history WHERE captured<:cutoff AND favorite=0") suspend fun prune(cutoff:Long)
    @Query("SELECT * FROM history WHERE id>:afterId ORDER BY id ASC LIMIT :limit") suspend fun exportBatch(afterId:Long,limit:Int):List<Record>
}
@Database(entities=[Record::class,Picture::class],version=2,exportSchema=false)
abstract class HistoryDatabase:RoomDatabase(){
    abstract fun history():HistoryDao
    companion object{
        @Volatile private var instance:HistoryDatabase?=null
        val migration=object:Migration(1,2){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE history_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, pkg TEXT NOT NULL, label TEXT NOT NULL, nkey TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, posted INTEGER NOT NULL, captured INTEGER NOT NULL, favorite INTEGER NOT NULL)")
                db.execSQL("INSERT INTO history_new(id,pkg,label,nkey,title,body,posted,captured,favorite) SELECT id,pkg,label,nkey,title,body,posted,posted,0 FROM history")
                db.execSQL("DROP TABLE history")
                db.execSQL("ALTER TABLE history_new RENAME TO history")
                db.execSQL("CREATE INDEX index_history_pkg_captured_id ON history(pkg,captured,id)")
                db.execSQL("CREATE INDEX index_history_captured_id ON history(captured,id)")
                db.execSQL("CREATE INDEX index_history_nkey_id ON history(nkey,id)")
                db.execSQL("CREATE TABLE pictures (recordId INTEGER NOT NULL PRIMARY KEY, jpeg BLOB NOT NULL, FOREIGN KEY(recordId) REFERENCES history(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        fun get(c:Context):HistoryDatabase=instance?:synchronized(this){
            instance?:Room.databaseBuilder(c.applicationContext,HistoryDatabase::class.java,"history.db").addMigrations(migration).build().also{instance=it}
        }
    }
}
