package com.m99.customwatchapp.db;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(
        entities = {SampleEntity.class, OutboxEntity.class, DeviceStateEntity.class, ActivitySessionEntity.class},
        version = 2,
        exportSchema = false
)
public abstract class WatchDatabase extends RoomDatabase {
    private static volatile WatchDatabase INSTANCE;

    /**
     * Schema 1 -> 2:
     * - adds the optional session columns to {@code samples} (startTs, endTs, durationMs, state);
     * - creates the {@code activity_sessions} table and its indices.
     *
     * <p>Existing {@code samples}/{@code outbox}/{@code device_state} rows are preserved.
     * The column/index definitions mirror exactly what Room generates for the current
     * entities, so Room's post-migration schema validation passes.</p>
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            addColumnIfMissing(db, "samples", "startTs", "INTEGER");
            addColumnIfMissing(db, "samples", "endTs", "INTEGER");
            addColumnIfMissing(db, "samples", "durationMs", "INTEGER");
            addColumnIfMissing(db, "samples", "state", "TEXT");

            // These indices already existed in v1; IF NOT EXISTS keeps old/dev installs valid.
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_samples_sensor_ts` ON `samples` (`sensor`, `ts`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_samples_synced` ON `samples` (`synced`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_samples_ts` ON `samples` (`ts`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `activity_sessions` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`type` TEXT NOT NULL, "
                    + "`startTs` INTEGER NOT NULL, "
                    + "`endTs` INTEGER NOT NULL, "
                    + "`confidence` REAL, "
                    + "`source` TEXT, "
                    + "`state` TEXT NOT NULL, "
                    + "`notes` TEXT, "
                    + "`synced` INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_sessions_type_startTs` ON `activity_sessions` (`type`, `startTs`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_sessions_endTs` ON `activity_sessions` (`endTs`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_sessions_synced` ON `activity_sessions` (`synced`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_sessions_startTs` ON `activity_sessions` (`startTs`)");
        }
    };

    private static void addColumnIfMissing(SupportSQLiteDatabase db, String table, String column, String type) {
        if (!hasColumn(db, table, column)) {
            db.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `" + column + "` " + type);
        }
    }

    private static boolean hasColumn(SupportSQLiteDatabase db, String table, String column) {
        try (Cursor cursor = db.query("PRAGMA table_info(`" + table + "`)")) {
            int nameIndex = cursor.getColumnIndex("name");
            if (nameIndex < 0) return false;
            while (cursor.moveToNext()) {
                if (column.equals(cursor.getString(nameIndex))) return true;
            }
        }
        return false;
    }

    public abstract WatchDao watchDao();

    public static WatchDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (WatchDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    WatchDatabase.class,
                                    "gadgetbridge_watch.db")
                            .addMigrations(MIGRATION_1_2)
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
