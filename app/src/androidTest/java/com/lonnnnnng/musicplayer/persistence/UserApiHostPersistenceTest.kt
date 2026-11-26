package com.lonnnnnng.musicplayer.persistence

import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.userapi.UserApiLoadResult
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import com.lonnnnnng.musicplayer.userapi.UserApiUpdateAlert
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class UserApiHostPersistenceTest {
    @Test fun staleLoadCannotReenableUpdateAlerts() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=File(context.cacheDir,"host-preferences-${UUID.randomUUID()}").apply { mkdirs() }
        val isolated=object:ContextWrapper(context) {
            override fun getApplicationContext()=this
            override fun getFilesDir()=directory
        }
        val db=Room.inMemoryDatabaseBuilder(context,AppDatabase::class.java).build()
        val repository=UserApiRepository(isolated,db)
        try {
            val script=UserApiScript("source","source","",rawScript="script",allowShowUpdateAlert=true)
            val stale=UserApiLoadResult(script,emptyList())
            repository.saveLoadedUserApi(stale)
            repository.setUpdateAlertAllowed(script.id,false)
            repository.saveLoadedUserApi(stale)
            assertFalse(repository.loadCurrentUserApi()!!.script.allowShowUpdateAlert)
        } finally { db.close(); directory.deleteRecursively() }
    }

    @Test fun preferencesKeepConfigsAndDismissedUpdatesSeparatePerSource() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val id="host-test-${UUID.randomUUID()}"
        val first=UserApiPreferences(context)
        val values=buildJsonObject { put("key","test-value") }
        first.write(id,values)
        val alert=UserApiUpdateAlert(id,"test","version 2","https://example.test/update")
        first.dismissUpdate(alert)
        val second=UserApiPreferences(context)
        assertEquals(values,second.read(id))
        assertTrue(second.wasUpdateDismissed(alert))
        assertFalse(second.wasUpdateDismissed(alert.copy(log="version 3")))
        assertNull(second.read("$id-other"))
        assertFalse(second.wasUpdateDismissed(alert.copy(scriptId="$id-other")))
    }
}
