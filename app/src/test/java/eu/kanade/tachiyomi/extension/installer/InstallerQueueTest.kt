package eu.kanade.tachiyomi.extension.installer

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.extension.ExtensionManager
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class InstallerQueueTest {

    @BeforeEach
    fun setUp() {
        startKoin { modules(module { single { mockk<ExtensionManager>(relaxed = true) } }) }
    }

    @AfterEach
    fun tearDown() {
        stopKoin()
    }

    private class FakeInstaller(context: Context, finished: (Installer) -> Unit) : Installer(context, finished) {
        override var ready = true
        val processed: MutableList<Long> = Collections.synchronizedList(mutableListOf<Long>())
        val errors: MutableList<Throwable> = Collections.synchronizedList(mutableListOf<Throwable>())
        val pool = Executors.newFixedThreadPool(2)

        override fun processEntry(entry: Entry) {
            processed += entry.downloadId
            pool.execute {
                try {
                    continueQueue(true)
                } catch (e: Throwable) {
                    errors += e
                }
            }
        }
    }

    @Test
    fun `entries added and finished from several threads are each installed once`() {
        val installer = FakeInstaller(mockk(relaxed = true)) {}
        val errors = installer.errors
        val adders = Executors.newFixedThreadPool(4)
        val total = 4_000
        val done = CountDownLatch(total)
        repeat(total) { id ->
            adders.execute {
                try {
                    installer.addToQueue(id.toLong(), "pkg$id", mockk<Uri>(relaxed = true))
                    installer.isInQueue("pkg${id / 2}")
                } catch (e: Throwable) {
                    errors += e
                } finally {
                    done.countDown()
                }
            }
        }
        assertTrue(done.await(30, TimeUnit.SECONDS))
        adders.shutdown()
        val deadline = System.currentTimeMillis() + 30_000
        while (installer.processed.size < total && System.currentTimeMillis() < deadline) Thread.sleep(10)
        installer.pool.shutdown()

        assertEquals(emptyList<Throwable>(), errors)
        assertEquals((0L until total).toList(), installer.processed.sorted())
    }
}
