package yokai.core.di

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import co.touchlab.kermit.Logger
import io.requery.android.database.DatabaseErrorHandler
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import io.requery.android.database.sqlite.SQLiteDatabase
import yokai.data.Database

internal fun createDatabaseDriver(context: Context, name: String): SqlDriver {
    val schema = downgradeTolerantSchema(context, name)
    return AndroidSqliteDriver(
        schema = schema,
        context = context,
        name = name,
        factory = RequerySQLiteOpenHelperFactory(),
        callback = object : AndroidSqliteDriver.Callback(schema) {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                setPragma(db, "foreign_keys = ON")
                setPragma(db, "journal_mode = WAL")
                setPragma(db, "synchronous = NORMAL")
            }

            private fun setPragma(db: SupportSQLiteDatabase, pragma: String) {
                val cursor = db.query("PRAGMA $pragma")
                cursor.moveToFirst()
                cursor.close()
            }

            // Not sure if this is still needed, but just in case
            override fun onConfigure(db: SupportSQLiteDatabase) {
                db.setForeignKeyConstraintsEnabled(true)
            }

            override fun onCreate(db: SupportSQLiteDatabase) {
                Logger.d { "Creating new database..." }
                super.onCreate(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                if (oldVersion < newVersion) {
                    Logger.d { "Upgrading database from $oldVersion to $newVersion" }
                    super.onUpgrade(db, oldVersion, newVersion)
                }
            }
        },
    )
}

// Overriding onDowngrade is not enough: the open helper lowers user_version right after it, so the
// next update would run migrations the database already has and fail. Opening a newer database at its
// own version leaves user_version alone. This relies on migrations being additive.
private fun downgradeTolerantSchema(context: Context, name: String): SqlSchema<QueryResult.Value<Unit>> {
    val storedVersion = storedDatabaseVersion(context, name)
    if (storedVersion <= Database.Schema.version) return Database.Schema

    Logger.w { "Database version $storedVersion is newer than ${Database.Schema.version}, opening it as is" }
    return object : SqlSchema<QueryResult.Value<Unit>> by Database.Schema {
        override val version = storedVersion
    }
}

private fun storedDatabaseVersion(context: Context, name: String): Long {
    val file = context.getDatabasePath(name)
    if (!file.exists()) return 0
    return try {
        // The default error handler deletes a corrupt database
        val keepFile = DatabaseErrorHandler { }
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, keepFile)
        try {
            db.version.toLong()
        } finally {
            db.close()
        }
    } catch (e: SQLiteException) {
        Logger.w(e) { "Couldn't read the database version" }
        0
    }
}
