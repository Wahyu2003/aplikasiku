package com.skyzn.notihistory.modern

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryDatabaseTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun migrationPreservesRowsAndNewFields()=runBlocking{
        val name="migration-test.db"
        context.deleteDatabase(name)
        val file=context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file,null).use{db->
            db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, pkg TEXT NOT NULL, label TEXT NOT NULL, nkey TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, posted INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX history_pkg ON history(pkg,posted DESC,id DESC)")
            db.execSQL("CREATE INDEX history_key ON history(nkey,id DESC)")
            db.execSQL("INSERT INTO history VALUES(42,'app.a','A','key','Title','Body',100)")
            db.version=1
        }
        val db=Room.databaseBuilder(context,HistoryDatabase::class.java,name).addMigrations(HistoryDatabase.migration).build()
        try{
            val row=db.history().detail(42).first()!!
            assertEquals("Body",row.body);assertEquals(100L,row.captured);assertFalse(row.favorite)
            assertTrue(db.history().insert(Record(pkg="app.b",label="B",nkey="b",title="B",body="",posted=200))>42)
        }finally{db.close();context.deleteDatabase(name)}
    }
    @Test fun newestUpdatesSearchFavoritesAndDeletion()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,HistoryDatabase::class.java).build()
        try{
            val dao=db.history()
            val a=dao.insert(Record(pkg="app.a",label="A",nkey="a",title="First",body="Text",posted=100,captured=100))
            val b=dao.insert(Record(pkg="app.b",label="B",nkey="b",title="Other",body="Message",posted=200,captured=200))
            val update=dao.insert(Record(pkg="app.a",label="A",nkey="a",title="Updated",body="Hello",posted=100,captured=300))
            assertEquals(listOf("app.a","app.b"),dao.groups().first().map{it.pkg})
            assertEquals(listOf(update,b,a),dao.records(null,false,0,Long.MAX_VALUE,"",100).first().map{it.id})
            assertEquals(listOf(update),dao.records("app.a",false,0,Long.MAX_VALUE,"hello",100).first().map{it.id})
            assertEquals(listOf(b),dao.records(null,false,200,201,"",100).first().map{it.id})
            assertEquals(listOf(update),dao.records(null,false,300,301,"",100).first().map{it.id})
            assertEquals(listOf(b),dao.records(null,false,0,Long.MAX_VALUE,"",1,1).first().map{it.id})
            dao.favorite(update,true);dao.prune(500)
            assertEquals(listOf(update),dao.records(null,true,0,Long.MAX_VALUE,"",100).first().map{it.id})
            dao.picture(Picture(update,byteArrayOf(1,2,3)))
            assertArrayEquals(byteArrayOf(1,2,3),dao.pictureFor(update).first())
            dao.delete(update);assertNull(dao.pictureFor(update).first())
        }finally{db.close()}
    }
}
