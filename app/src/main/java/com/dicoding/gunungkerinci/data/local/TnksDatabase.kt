package com.dicoding.gunungkerinci.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogDao
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteDao
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.TrackingPostDao
import com.dicoding.gunungkerinci.data.local.checkpoint.TrackingPostEntity
import com.dicoding.gunungkerinci.data.local.disaster.PendingDisasterReportDao
import com.dicoding.gunungkerinci.data.local.disaster.PendingDisasterReportEntity
//import com.dicoding.gunungkerinci.data.local.message.PendingEmergencyMessageDao
//import com.dicoding.gunungkerinci.data.local.message.PendingEmergencyMessageEntity
import com.dicoding.gunungkerinci.data.local.sos.PendingChatDao
import com.dicoding.gunungkerinci.data.local.sos.PendingChatEntity
import com.dicoding.gunungkerinci.data.local.sos.PendingSosDao
import com.dicoding.gunungkerinci.data.local.sos.PendingSosEntity
import com.dicoding.gunungkerinci.data.local.warning.PeringatanDiniDao
import com.dicoding.gunungkerinci.data.local.warning.PeringatanDiniEntity
import com.dicoding.gunungkerinci.data.local.warning.PeringatanDiniMetaEntity

@Database(
    entities = [
        TrackingPostEntity::class,
        CheckpointLogEntity::class,
        PendingCheckpointMemberNoteEntity::class,
        PendingSosEntity::class,
        PendingChatEntity::class,
//        PendingEmergencyMessageEntity::class,
        PendingDisasterReportEntity::class,
        PeringatanDiniEntity::class,
        PeringatanDiniMetaEntity::class
    ],
    version = 24,
    exportSchema = false
)
abstract class TnksDatabase : RoomDatabase() {
    abstract fun trackingPostDao(): TrackingPostDao
    abstract fun checkpointLogDao(): CheckpointLogDao
    abstract fun pendingCheckpointMemberNoteDao(): PendingCheckpointMemberNoteDao
    abstract fun pendingSosDao(): PendingSosDao
    abstract fun pendingChatDao(): PendingChatDao
//    abstract fun pendingEmergencyMessageDao(): PendingEmergencyMessageDao
    abstract fun pendingDisasterReportDao(): PendingDisasterReportDao
    abstract fun peringatanDiniDao(): PeringatanDiniDao

    companion object {
        internal val CHECKPOINT_MEMBER_NOTE_MIGRATION = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `pending_checkpoint_member_notes` (
                        `id` TEXT NOT NULL,
                        `owner_key` TEXT NOT NULL,
                        `id_booking` TEXT NOT NULL,
                        `id_pendaki` TEXT NOT NULL,
                        `id_post` INTEGER NOT NULL,
                        `phase` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `base_version` INTEGER NOT NULL,
                        `id_client_event` TEXT NOT NULL,
                        `revision` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `sync_status` TEXT NOT NULL,
                        `retry_count` INTEGER NOT NULL,
                        `rejection_reason` TEXT,
                        PRIMARY KEY(`id`)
                    )"""
                )
            }
        }
        internal val CHECKPOINT_QR_MIGRATION = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE checkpoint_logs ADD COLUMN qr_code_value TEXT")
            }
        }
        internal val CLIENT_EVENT_PREFIX_MIGRATION = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Salin tabel agar rename juga kompatibel dengan SQLite Android lama.
                db.execSQL("""CREATE TABLE `checkpoint_logs_event_new` (`id` TEXT NOT NULL, `server_id` INTEGER, `id_booking` TEXT NOT NULL, `id_pendaki` TEXT NOT NULL, `id_post` INTEGER NOT NULL, `phase` TEXT NOT NULL, `id_client_event` TEXT, `is_summit` INTEGER NOT NULL DEFAULT 0, `method` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, `altitude` REAL, `accuracy` REAL, `battery_level` INTEGER, `checked_at` INTEGER NOT NULL, `sync_status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `location_recorded_at` INTEGER, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `checkpoint_logs_event_new` (`id`, `server_id`, `id_booking`, `id_pendaki`, `id_post`, `phase`, `id_client_event`, `is_summit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `battery_level`, `checked_at`, `sync_status`, `retry_count`, `location_recorded_at`) SELECT `id`, `server_id`, `id_booking`, `id_pendaki`, `id_post`, `phase`, `client_event_id`, `is_summit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `battery_level`, `checked_at`, `sync_status`, `retry_count`, `location_recorded_at` FROM `checkpoint_logs`")
                db.execSQL("DROP TABLE `checkpoint_logs`")
                db.execSQL("ALTER TABLE `checkpoint_logs_event_new` RENAME TO `checkpoint_logs`")
            }
        }

        internal val CONSISTENT_COLUMN_NAMES_MIGRATION = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE `tracking_posts_naming_new` (`id` INTEGER NOT NULL, `id_gate` INTEGER NOT NULL, `nama` TEXT NOT NULL, `urutan` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `altitude` REAL, `radius_meter` REAL NOT NULL, `qr_code_value` TEXT, `status` TEXT NOT NULL, `estimated_time_minutes` INTEGER, `temperature_c` REAL, `distance_to_summit_m` INTEGER, `distance_to_next_m` INTEGER, `is_summit` INTEGER NOT NULL DEFAULT 0, `estimated_descent_time_minutes` INTEGER, `mountain_status` TEXT, `map_image_url` TEXT, `water_source_status` TEXT, `camping_status` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `tracking_posts_naming_new` (`id`, `id_gate`, `nama`, `urutan`, `latitude`, `longitude`, `altitude`, `radius_meter`, `qr_code_value`, `status`, `estimated_time_minutes`, `temperature_c`, `distance_to_summit_m`, `distance_to_next_m`, `is_summit`, `estimated_descent_time_minutes`, `mountain_status`, `map_image_url`, `water_source_status`, `camping_status`) SELECT `id`, `gateId`, `name`, `order`, `latitude`, `longitude`, `altitude`, `radiusMeter`, `qrCodeValue`, `status`, `estimatedTimeMinutes`, `temperatureC`, `distanceToSummitM`, `distanceToNextM`, `isSummit`, `estimatedDescentTimeMinutes`, `mountainStatus`, `mapImageUrl`, `waterSourceStatus`, `campingStatus` FROM `tracking_posts`")
                db.execSQL("DROP TABLE `tracking_posts`")
                db.execSQL("ALTER TABLE `tracking_posts_naming_new` RENAME TO `tracking_posts`")
                db.execSQL("""CREATE TABLE `checkpoint_logs_naming_new` (`id` TEXT NOT NULL, `server_id` INTEGER, `id_booking` TEXT NOT NULL, `id_pendaki` TEXT NOT NULL, `id_post` INTEGER NOT NULL, `phase` TEXT NOT NULL, `client_event_id` TEXT, `is_summit` INTEGER NOT NULL DEFAULT 0, `method` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, `altitude` REAL, `accuracy` REAL, `battery_level` INTEGER, `checked_at` INTEGER NOT NULL, `sync_status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `location_recorded_at` INTEGER, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `checkpoint_logs_naming_new` (`id`, `server_id`, `id_booking`, `id_pendaki`, `id_post`, `phase`, `client_event_id`, `is_summit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `battery_level`, `checked_at`, `sync_status`, `retry_count`, `location_recorded_at`) SELECT `id`, `serverId`, `bookingId`, `pendakiId`, `postId`, `phase`, `clientEventId`, `isSummit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `batteryLevel`, `checkedAt`, `syncStatus`, `retryCount`, `locationRecordedAt` FROM `checkpoint_logs`")
                db.execSQL("DROP TABLE `checkpoint_logs`")
                db.execSQL("ALTER TABLE `checkpoint_logs_naming_new` RENAME TO `checkpoint_logs`")
                db.execSQL("""CREATE TABLE `pending_sos_naming_new` (`id` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `severity` TEXT NOT NULL, `message` TEXT, `created_at` INTEGER NOT NULL, `sync_status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `owner_key` TEXT NOT NULL DEFAULT '', `rejection_reason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_sos_naming_new` (`id`, `latitude`, `longitude`, `severity`, `message`, `created_at`, `sync_status`, `retry_count`, `owner_key`, `rejection_reason`) SELECT `id`, `latitude`, `longitude`, `severity`, `message`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason` FROM `pending_sos`")
                db.execSQL("DROP TABLE `pending_sos`")
                db.execSQL("ALTER TABLE `pending_sos_naming_new` RENAME TO `pending_sos`")
                db.execSQL("""CREATE TABLE `pending_sos_chats_naming_new` (`id` TEXT NOT NULL, `id_sos` INTEGER NOT NULL, `type` TEXT NOT NULL, `content` TEXT, `image_path` TEXT, `created_at` INTEGER NOT NULL, `sync_status` TEXT NOT NULL, `retry_count` INTEGER NOT NULL, `owner_key` TEXT NOT NULL DEFAULT '', `rejection_reason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_sos_chats_naming_new` (`id`, `id_sos`, `type`, `content`, `image_path`, `created_at`, `sync_status`, `retry_count`, `owner_key`, `rejection_reason`) SELECT `id`, `sosId`, `type`, `content`, `imagePath`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason` FROM `pending_sos_chats`")
                db.execSQL("DROP TABLE `pending_sos_chats`")
                db.execSQL("ALTER TABLE `pending_sos_chats_naming_new` RENAME TO `pending_sos_chats`")
                db.execSQL("""CREATE TABLE `pending_disaster_reports_naming_new` (`id` TEXT NOT NULL, `owner_key` TEXT NOT NULL, `potensi_bencana` TEXT NOT NULL, `deskripsi` TEXT NOT NULL, `lokasi` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `location_recorded_at` INTEGER NOT NULL, `accuracy` REAL, `created_at` INTEGER NOT NULL, `attachment_path` TEXT, `attachment_mime` TEXT, `sync_status` TEXT NOT NULL, `rejection_reason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_disaster_reports_naming_new` (`id`, `owner_key`, `potensi_bencana`, `deskripsi`, `lokasi`, `latitude`, `longitude`, `location_recorded_at`, `accuracy`, `created_at`, `attachment_path`, `attachment_mime`, `sync_status`, `rejection_reason`) SELECT `id`, `ownerKey`, `potensiBencana`, `deskripsi`, `lokasi`, `latitude`, `longitude`, `locationRecordedAt`, `accuracy`, `createdAt`, `attachmentPath`, `attachmentMime`, `syncStatus`, `rejectionReason` FROM `pending_disaster_reports`")
                db.execSQL("DROP TABLE `pending_disaster_reports`")
                db.execSQL("ALTER TABLE `pending_disaster_reports_naming_new` RENAME TO `pending_disaster_reports`")
                db.execSQL("""CREATE TABLE `peringatan_dini_cache_naming_new` (`id` INTEGER NOT NULL, `type` TEXT, `title` TEXT, `description` TEXT, `latitude` REAL, `longitude` REAL, `severity` TEXT, `created_at` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `peringatan_dini_cache_naming_new` (`id`, `type`, `title`, `description`, `latitude`, `longitude`, `severity`, `created_at`) SELECT `id`, `type`, `title`, `description`, `latitude`, `longitude`, `severity`, `createdAt` FROM `peringatan_dini_cache`")
                db.execSQL("DROP TABLE `peringatan_dini_cache`")
                db.execSQL("ALTER TABLE `peringatan_dini_cache_naming_new` RENAME TO `peringatan_dini_cache`")
                db.execSQL("""CREATE TABLE `peringatan_dini_meta_naming_new` (`id` INTEGER NOT NULL, `owner_key` TEXT NOT NULL, `last_sync_epoch_millis` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `peringatan_dini_meta_naming_new` (`id`, `owner_key`, `last_sync_epoch_millis`) SELECT `id`, `ownerKey`, `lastSyncEpochMillis` FROM `peringatan_dini_meta`")
                db.execSQL("DROP TABLE `peringatan_dini_meta`")
                db.execSQL("ALTER TABLE `peringatan_dini_meta_naming_new` RENAME TO `peringatan_dini_meta`")
            }
        }


        internal val LOCAL_ID_AND_POST_INFO_MIGRATION = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rebuild tabel agar kompatibel dengan SQLite pada Android lama; nilai ID tetap.
                db.execSQL("""CREATE TABLE `tracking_posts_new` (`id` INTEGER NOT NULL, `gateId` INTEGER NOT NULL, `name` TEXT NOT NULL, `order` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `altitude` REAL, `radiusMeter` REAL NOT NULL, `qrCodeValue` TEXT, `status` TEXT NOT NULL, `estimatedTimeMinutes` INTEGER, `temperatureC` REAL, `distanceToSummitM` INTEGER, `distanceToNextM` INTEGER, `isSummit` INTEGER NOT NULL DEFAULT 0, `estimatedDescentTimeMinutes` INTEGER, `mountainStatus` TEXT, `mapImageUrl` TEXT, `waterSourceStatus` TEXT, `campingStatus` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `tracking_posts_new` (`id`, `gateId`, `name`, `order`, `latitude`, `longitude`, `altitude`, `radiusMeter`, `qrCodeValue`, `status`, `estimatedTimeMinutes`, `temperatureC`, `distanceToSummitM`, `distanceToNextM`, `isSummit`, `estimatedDescentTimeMinutes`, `mountainStatus`, `mapImageUrl`, `waterSourceStatus`, `campingStatus`) SELECT `id`, `gateId`, `name`, `order`, `latitude`, `longitude`, `altitude`, `radiusMeter`, `qrCodeValue`, `status`, `estimatedTimeMinutes`, `temperatureC`, `distanceToSummitM`, `distanceToNextM`, `isSummit`, `estimatedDescentTimeMinutes`, `mountainStatus`, `mapImageUrl`, `waterSourceStatus`, `campingStatus` FROM `tracking_posts`")
                db.execSQL("DROP TABLE `tracking_posts`")
                db.execSQL("ALTER TABLE `tracking_posts_new` RENAME TO `tracking_posts`")
                db.execSQL("""CREATE TABLE `checkpoint_logs_new` (`id` TEXT NOT NULL, `serverId` INTEGER, `bookingId` TEXT NOT NULL, `pendakiId` TEXT NOT NULL, `postId` INTEGER NOT NULL, `phase` TEXT NOT NULL, `clientEventId` TEXT, `isSummit` INTEGER NOT NULL DEFAULT 0, `method` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, `altitude` REAL, `accuracy` REAL, `batteryLevel` INTEGER, `checkedAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `locationRecordedAt` INTEGER, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `checkpoint_logs_new` (`id`, `serverId`, `bookingId`, `pendakiId`, `postId`, `phase`, `clientEventId`, `isSummit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `batteryLevel`, `checkedAt`, `syncStatus`, `retryCount`, `locationRecordedAt`) SELECT `localId`, `serverId`, `bookingId`, `pendakiId`, `postId`, `phase`, `clientEventId`, `isSummit`, `method`, `latitude`, `longitude`, `altitude`, `accuracy`, `batteryLevel`, `checkedAt`, `syncStatus`, `retryCount`, `locationRecordedAt` FROM `checkpoint_logs`")
                db.execSQL("DROP TABLE `checkpoint_logs`")
                db.execSQL("ALTER TABLE `checkpoint_logs_new` RENAME TO `checkpoint_logs`")
                db.execSQL("""CREATE TABLE `pending_sos_new` (`id` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `severity` TEXT NOT NULL, `message` TEXT, `createdAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `ownerKey` TEXT NOT NULL DEFAULT '', `rejectionReason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_sos_new` (`id`, `latitude`, `longitude`, `severity`, `message`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason`) SELECT `localId`, `latitude`, `longitude`, `severity`, `message`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason` FROM `pending_sos`")
                db.execSQL("DROP TABLE `pending_sos`")
                db.execSQL("ALTER TABLE `pending_sos_new` RENAME TO `pending_sos`")
                db.execSQL("""CREATE TABLE `pending_sos_chats_new` (`id` TEXT NOT NULL, `sosId` INTEGER NOT NULL, `type` TEXT NOT NULL, `content` TEXT, `imagePath` TEXT, `createdAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `ownerKey` TEXT NOT NULL DEFAULT '', `rejectionReason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_sos_chats_new` (`id`, `sosId`, `type`, `content`, `imagePath`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason`) SELECT `localId`, `sosId`, `type`, `content`, `imagePath`, `createdAt`, `syncStatus`, `retryCount`, `ownerKey`, `rejectionReason` FROM `pending_sos_chats`")
                db.execSQL("DROP TABLE `pending_sos_chats`")
                db.execSQL("ALTER TABLE `pending_sos_chats_new` RENAME TO `pending_sos_chats`")
                db.execSQL("""CREATE TABLE `pending_disaster_reports_new` (`id` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `potensiBencana` TEXT NOT NULL, `deskripsi` TEXT NOT NULL, `lokasi` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `locationRecordedAt` INTEGER NOT NULL, `accuracy` REAL, `createdAt` INTEGER NOT NULL, `attachmentPath` TEXT, `attachmentMime` TEXT, `syncStatus` TEXT NOT NULL, `rejectionReason` TEXT, PRIMARY KEY(`id`))""")
                db.execSQL("INSERT INTO `pending_disaster_reports_new` (`id`, `ownerKey`, `potensiBencana`, `deskripsi`, `lokasi`, `latitude`, `longitude`, `locationRecordedAt`, `accuracy`, `createdAt`, `attachmentPath`, `attachmentMime`, `syncStatus`, `rejectionReason`) SELECT `localId`, `ownerKey`, `potensiBencana`, `deskripsi`, `lokasi`, `latitude`, `longitude`, `locationRecordedAt`, `accuracy`, `createdAt`, `attachmentPath`, `attachmentMime`, `syncStatus`, `rejectionReason` FROM `pending_disaster_reports`")
                db.execSQL("DROP TABLE `pending_disaster_reports`")
                db.execSQL("ALTER TABLE `pending_disaster_reports_new` RENAME TO `pending_disaster_reports`")
            }
        }

        internal val POST_DEFAULT_COMPATIBILITY_MIGRATION = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // mountainStatus nullable menerima tabel lama dengan/tanpa DEFAULT NULL.
                // Tidak perlu menulis ulang tabel; Room memperbarui identitas skema.
            }
        }

        internal val SOS_ACCOUNT_MIGRATION = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("pending_sos", "pending_sos_chats")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN ownerKey TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN rejectionReason TEXT")
                    // Identitas antrean lama tidak dapat ditebak dari akun yang sedang login.
                    db.execSQL("UPDATE $table SET syncStatus = 'REJECTED', rejectionReason = 'Akun asal antrean lama tidak diketahui. Data tetap disimpan.' WHERE syncStatus != 'SENT'")
                }
            }
        }

        internal val POST_INFO_MIGRATION = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracking_posts ADD COLUMN waterSourceStatus TEXT")
                db.execSQL("ALTER TABLE tracking_posts ADD COLUMN campingStatus TEXT")
            }
        }

        @Volatile
        private var INSTANCE: TnksDatabase? = null

        fun getInstance(context: Context): TnksDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TnksDatabase::class.java,
                    "tnks_safety.db"
                )
                    .addMigrations(object : Migration(7, 8) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN estimatedTimeMinutes INTEGER")
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN infoIsDummy INTEGER NOT NULL DEFAULT 0")
                        }
                    })
                    .addMigrations(object : Migration(8, 9) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            // Version 8 was used with two variants of tracking_posts.
                            val columns = mutableSetOf<String>()
                            db.query("PRAGMA table_info(tracking_posts)").use { cursor ->
                                val nameIndex = cursor.getColumnIndexOrThrow("name")
                                while (cursor.moveToNext()) columns += cursor.getString(nameIndex)
                            }
                            if ("estimatedTimeMinutes" !in columns) {
                                db.execSQL("ALTER TABLE tracking_posts ADD COLUMN estimatedTimeMinutes INTEGER")
                            }
                            if ("infoIsDummy" !in columns) {
                                db.execSQL("ALTER TABLE tracking_posts ADD COLUMN infoIsDummy INTEGER NOT NULL DEFAULT 0")
                            }
                        }
                    })
                    .addMigrations(object : Migration(9, 10) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN temperatureC REAL")
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN distanceToSummitM INTEGER")
                        }
                    })
                    .addMigrations(object : Migration(10, 11) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN distanceToNextM INTEGER")
                        }
                    })
                    .addMigrations(object : Migration(11, 12) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            // Konfigurasi pos: puncak + durasi turun.
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN isSummit INTEGER NOT NULL DEFAULT 0")
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN estimatedDescentTimeMinutes INTEGER")
                            // Log check-in: fase + identitas event idempoten + penanda summit.
                            db.execSQL("ALTER TABLE checkpoint_logs ADD COLUMN phase TEXT NOT NULL DEFAULT 'naik'")
                            db.execSQL("ALTER TABLE checkpoint_logs ADD COLUMN clientEventId TEXT")
                            db.execSQL("ALTER TABLE checkpoint_logs ADD COLUMN isSummit INTEGER NOT NULL DEFAULT 0")
                            // Semua log lama adalah naik: tambahkan "_naik" ke localId (kunci utama).
                            db.execSQL("UPDATE checkpoint_logs SET localId = localId || '_naik'")
                        }
                    })
                    .addMigrations(object : Migration(12, 13) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN mapImageUrl TEXT")
                        }
                    })
                    .addMigrations(object : Migration(13, 14) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE tracking_posts ADD COLUMN mountainStatus TEXT")
                        }
                    })
                    .addMigrations(POST_INFO_MIGRATION)
                    .addMigrations(SOS_ACCOUNT_MIGRATION)
                    .addMigrations(POST_DEFAULT_COMPATIBILITY_MIGRATION)
                    .addMigrations(object : Migration(17, 18) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("ALTER TABLE checkpoint_logs ADD COLUMN locationRecordedAt INTEGER")
                        }
                    })
                    .addMigrations(object : Migration(18, 19) {
                        override fun migrate(db: SupportSQLiteDatabase) {
                            db.execSQL("""CREATE TABLE IF NOT EXISTS pending_disaster_reports (
                                localId TEXT NOT NULL PRIMARY KEY, ownerKey TEXT NOT NULL,
                                potensiBencana TEXT NOT NULL, deskripsi TEXT NOT NULL, lokasi TEXT NOT NULL,
                                latitude REAL NOT NULL, longitude REAL NOT NULL, locationRecordedAt INTEGER NOT NULL,
                                accuracy REAL, createdAt INTEGER NOT NULL, attachmentPath TEXT, attachmentMime TEXT,
                                syncStatus TEXT NOT NULL, rejectionReason TEXT
                            )""")
                        }
                    })
                    .addMigrations(LOCAL_ID_AND_POST_INFO_MIGRATION)
                    .addMigrations(CONSISTENT_COLUMN_NAMES_MIGRATION)
                    .addMigrations(CLIENT_EVENT_PREFIX_MIGRATION)
                    .addMigrations(CHECKPOINT_QR_MIGRATION)
                    .addMigrations(CHECKPOINT_MEMBER_NOTE_MIGRATION)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
        }
    }
}
