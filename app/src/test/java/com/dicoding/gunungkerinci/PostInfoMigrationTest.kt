package com.dicoding.gunungkerinci

import androidx.test.core.app.ApplicationProvider
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class PostInfoMigrationTest {
    @Test fun `migration adds nullable information and preserves cached posts and pending events`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "post-info-migration-test.db"
        context.deleteDatabase(name)
        fun helper(version: Int) = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE tracking_posts (id INTEGER PRIMARY KEY, name TEXT, distanceToSummitM INTEGER)")
                        db.execSQL("INSERT INTO tracking_posts VALUES (42, 'Shelter', 3500)")
                        db.execSQL("CREATE TABLE checkpoint_logs (localId TEXT PRIMARY KEY, syncStatus TEXT)")
                        db.execSQL("INSERT INTO checkpoint_logs VALUES ('check-in', 'PENDING')")
                        db.execSQL("CREATE TABLE pending_sos (localId TEXT PRIMARY KEY, syncStatus TEXT)")
                        db.execSQL("INSERT INTO pending_sos VALUES ('sos', 'PENDING')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        assertEquals(14, oldVersion)
                        assertEquals(15, newVersion)
                        TnksDatabase.POST_INFO_MIGRATION.migrate(db)
                    }
                }).build())
        helper(14).use { it.writableDatabase }
        helper(15).use { helper ->
            val db = helper.writableDatabase
            db.query("SELECT name, distanceToSummitM, waterSourceStatus, campingStatus FROM tracking_posts WHERE id = 42").use {
                assertTrue(it.moveToFirst())
                assertEquals("Shelter", it.getString(0))
                assertEquals(3500, it.getInt(1))
                assertTrue(it.isNull(2))
                assertTrue(it.isNull(3))
            }
            for (table in listOf("checkpoint_logs", "pending_sos")) {
                db.query("SELECT syncStatus FROM $table").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("PENDING", it.getString(0))
                }
            }
        }
        context.deleteDatabase(name)
    }
}
