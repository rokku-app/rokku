package yokai.domain.extension.repo.interactor

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.exception.SaveExtensionRepoException
import yokai.domain.extension.repo.model.ExtensionRepo
import yokai.domain.extension.repo.service.ExtensionRepoService

class EditExtensionRepoTest {

    private val base = "https://raw.githubusercontent.com/keiyoushi/extensions/repo"

    private fun repo(baseUrl: String, indexUrl: String) =
        ExtensionRepo(baseUrl, "Keiyoushi", "KEI", "https://keiyoushi.github.io", "key", indexUrl = indexUrl)

    private val repository: ExtensionRepoRepository = mockk(relaxUnitFun = true)
    private val service: ExtensionRepoService = mockk()
    private val interactor = CreateExtensionRepo(repository) { service }

    @Test
    fun `another index of the same repo updates it in place`() = runTest {
        val edited = repo(base, "$base/index.min.json")
        coEvery { service.resolve(base, "$base/index.min.json") } returns edited

        val result = interactor.awaitEdit(base, "$base/index.min.json")

        assertEquals(CreateExtensionRepo.Result.Success, result)
        coVerify { repository.updateRepository(edited) }
        coVerify(exactly = 0) { repository.insertRepository(any()) }
        coVerify(exactly = 0) { repository.deleteRepository(any()) }
    }

    @Test
    fun `a repo at another address replaces the old one`() = runTest {
        val newBase = "https://example.com/repo"
        val moved = repo(newBase, "$newBase/index.pb")
        coEvery { service.resolve(newBase, "$newBase/index.pb") } returns moved

        val result = interactor.awaitEdit(base, "$newBase/index.pb")

        assertEquals(CreateExtensionRepo.Result.Success, result)
        coVerify { repository.insertRepository(moved) }
        coVerify { repository.deleteRepository(base) }
    }

    @Test
    fun `signing key of another added repo is reported as already added`() = runTest {
        val edited = repo(base, "$base/repo.json")
        coEvery { service.resolve(base, "$base/repo.json") } returns edited
        coEvery { repository.updateRepository(edited) } throws SaveExtensionRepoException(RuntimeException())

        assertEquals(CreateExtensionRepo.Result.RepoAlreadyExists, interactor.awaitEdit(base, "$base/repo.json"))
    }

    @Test
    fun `same store under another file name is updated without a conflict prompt`() = runTest {
        val indexUrl = "$base/other.pb"
        val edited = repo(indexUrl, indexUrl)
        coEvery { service.resolve(indexUrl, indexUrl) } returns edited
        coEvery { repository.insertRepository(edited) } throws SaveExtensionRepoException(RuntimeException())
        coEvery { repository.getRepository(indexUrl) } returns null
        coEvery { repository.getRepositoryBySigningKeyFingerprint("key") } returns repo(base, "$base/index.pb")

        val result = interactor.awaitEdit(base, indexUrl)

        assertEquals(CreateExtensionRepo.Result.Success, result)
        coVerify { repository.replaceRepository(edited) }
        coVerify(exactly = 0) { repository.deleteRepository(any()) }
    }

    @Test
    fun `store with the signing key of a different repo still asks before replacing`() = runTest {
        val newBase = "https://example.com/repo"
        val moved = repo(newBase, "$newBase/index.pb")
        val other = repo("https://other.example/repo", "https://other.example/repo/index.pb")
        coEvery { service.resolve(newBase, "$newBase/index.pb") } returns moved
        coEvery { repository.insertRepository(moved) } throws SaveExtensionRepoException(RuntimeException())
        coEvery { repository.getRepository(newBase) } returns null
        coEvery { repository.getRepositoryBySigningKeyFingerprint("key") } returns other

        val result = interactor.awaitEdit(base, "$newBase/index.pb")

        assertEquals(CreateExtensionRepo.Result.DuplicateFingerprint(other, moved), result)
        coVerify(exactly = 0) { repository.replaceRepository(any()) }
        coVerify(exactly = 0) { repository.deleteRepository(any()) }
    }

    @Test
    fun `unreachable index keeps the repo as it was`() = runTest {
        coEvery { service.resolve(any(), any()) } returns null

        assertEquals(CreateExtensionRepo.Result.InvalidUrl, interactor.awaitEdit(base, "$base/missing.pb"))
        coVerify(exactly = 0) { repository.updateRepository(any()) }
        coVerify(exactly = 0) { repository.deleteRepository(any()) }
    }
}
