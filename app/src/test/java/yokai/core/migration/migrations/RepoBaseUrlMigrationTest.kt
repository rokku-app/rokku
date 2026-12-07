package yokai.core.migration.migrations

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import uy.kohesive.injekt.Injekt
import yokai.core.migration.MigrationContext
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.model.ExtensionRepo

class RepoBaseUrlMigrationTest {

    private val base = "https://raw.githubusercontent.com/keiyoushi/extensions/repo"

    private fun repo(baseUrl: String, fingerprint: String = "abc") =
        ExtensionRepo(baseUrl, "Keiyoushi", null, "https://keiyoushi.github.io", fingerprint)

    private fun mockRepository(vararg repos: ExtensionRepo): ExtensionRepoRepository {
        val repository: ExtensionRepoRepository = mockk(relaxUnitFun = true) {
            coEvery { getAll() } returns repos.toList()
            coEvery { getRepository(any()) } answers { repos.firstOrNull { it.baseUrl == firstArg<String>() } }
        }
        mockkObject(Injekt)
        every { Injekt.getInstanceOrNull<ExtensionRepoRepository>(ExtensionRepoRepository::class.java) } returns repository
        return repository
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(Injekt)
    }

    @Test
    fun `rewrites a repo saved with its index URL to the base URL`() = runTest {
        val broken = repo("https://github.com/keiyoushi/extensions/raw/repo/index.pb")
        val repository = mockRepository(broken)

        RepoBaseUrlMigration()(MigrationContext(dryRun = false))

        coVerify { repository.replaceRepository(broken.copy(baseUrl = base)) }
    }

    @Test
    fun `drops the broken row when the base URL was added again`() = runTest {
        val broken = repo("$base/index.min.json")
        val repository = mockRepository(broken, repo(base, fingerprint = "NOFINGERPRINT-1"))

        RepoBaseUrlMigration()(MigrationContext(dryRun = false))

        coVerify { repository.deleteRepository(broken.baseUrl) }
        coVerify(exactly = 0) { repository.replaceRepository(any()) }
    }

    @Test
    fun `leaves repos that already store a base URL untouched`() = runTest {
        val repository = mockRepository(repo(base))

        RepoBaseUrlMigration()(MigrationContext(dryRun = false))

        coVerify(exactly = 0) { repository.replaceRepository(any()) }
        coVerify(exactly = 0) { repository.deleteRepository(any()) }
    }
}
