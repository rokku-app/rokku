package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.network.HttpException
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SourceUnreachableTest {

    @Test
    fun `network failures and server errors mean the source is unreachable`() {
        UnknownHostException("example.org").isSourceUnreachable() shouldBe true
        ConnectException().isSourceUnreachable() shouldBe true
        SocketTimeoutException().isSourceUnreachable() shouldBe true
        HttpException(503).isSourceUnreachable() shouldBe true
        HttpException(429).isSourceUnreachable() shouldBe true
    }

    @Test
    fun `wrapped network failures count too`() {
        IllegalStateException("Failed to load chapters", SocketTimeoutException()).isSourceUnreachable() shouldBe true
    }

    @Test
    fun `entry errors don't mean the source is unreachable`() {
        HttpException(404).isSourceUnreachable() shouldBe false
        HttpException(403).isSourceUnreachable() shouldBe false
        IOException("Unexpected end of stream").isSourceUnreachable() shouldBe false
        Exception("No chapters found").isSourceUnreachable() shouldBe false
    }
}
