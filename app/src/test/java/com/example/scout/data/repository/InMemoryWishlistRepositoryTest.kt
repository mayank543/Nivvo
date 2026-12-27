package com.example.scout.data.repository

import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InMemoryWishlistRepositoryTest {

    @Test
    fun observeAll_sortsActiveFirstThenPriorityThenUpdatedAt() = runBlocking {
        val repo = InMemoryWishlistRepository()
        repo.upsert(item("paused-high", WishlistPriority.HIGH, isActive = false, updatedAt = 500))
        repo.upsert(item("active-low", WishlistPriority.LOW, isActive = true, updatedAt = 400))
        repo.upsert(item("active-high-old", WishlistPriority.HIGH, isActive = true, updatedAt = 100))
        repo.upsert(item("active-high-new", WishlistPriority.HIGH, isActive = true, updatedAt = 300))
        repo.upsert(item("active-med", WishlistPriority.MEDIUM, isActive = true, updatedAt = 200))

        val ids = repo.observeAll().first().map { it.id }
        assertEquals(
            listOf("active-high-new", "active-high-old", "active-med", "active-low", "paused-high"),
            ids
        )
    }

    @Test
    fun upsertAndDelete_updatesRepositoryState() = runBlocking {
        val repo = InMemoryWishlistRepository()
        val original = item("1", WishlistPriority.MEDIUM, isActive = true, updatedAt = 100)
        repo.upsert(original)
        assertEquals(original, repo.getById("1"))

        val updated = original.copy(title = "Updated title", updatedAtEpochMillis = 200)
        repo.upsert(updated)
        assertEquals("Updated title", repo.getById("1")?.title)
        assertEquals(1, repo.observeAll().first().size)

        repo.delete("1")
        assertNull(repo.getById("1"))
        assertEquals(0, repo.observeAll().first().size)
    }

    private fun item(
        id: String,
        priority: WishlistPriority,
        isActive: Boolean,
        updatedAt: Long
    ) = WishlistItem(
        id = id,
        title = "Item $id",
        priority = priority,
        isActive = isActive,
        createdAtEpochMillis = updatedAt,
        updatedAtEpochMillis = updatedAt
    )
}
