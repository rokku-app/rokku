package yokai.core.di

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import yokai.data.Database

@RunWith(AndroidJUnit4::class)
class DatabaseDriverTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "driver-test.db"

    @Before
    @After
    fun deleteDatabase() {
        context.deleteDatabase(name)
    }

    private fun <T> withDriver(block: (SqlDriver) -> T): T {
        val driver = createDatabaseDriver(context, name)
        return try {
            block(driver)
        } finally {
            driver.close()
        }
    }

    private fun SqlDriver.long(sql: String): Long = executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0)!!)
        },
        parameters = 0,
    ).value

    @Test
    fun newDatabaseGetsTheSchemaVersion() {
        assertEquals(Database.Schema.version, withDriver { it.long("PRAGMA user_version") })
    }

    @Test
    fun newerDatabaseOpensWithItsVersionAndDataKept() {
        val newer = Database.Schema.version + 1
        withDriver {
            it.execute(null, "ALTER TABLE categories ADD COLUMN future INTEGER NOT NULL DEFAULT 7", 0)
            it.execute(null, "PRAGMA user_version = $newer", 0)
        }
        withDriver {
            Database(it).categoriesQueries.insert("Kept", 0, 0, "")
            assertEquals(newer, it.long("PRAGMA user_version"))
        }
        withDriver {
            assertEquals(newer, it.long("PRAGMA user_version"))
            assertEquals(7L, it.long("SELECT future FROM categories WHERE name = 'Kept'"))
            assertEquals(1L, it.long("SELECT count(*) FROM categories WHERE name = 'Kept'"))
        }
    }
}
