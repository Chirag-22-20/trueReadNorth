package com.sujanix.truereadlink.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test

class BaseRepositoryTest {
    private val repository = TestRepository()

    @Test
    fun cancellationIsPropagated() {
        assertThrows(CancellationException::class.java) {
            runBlocking { repository.execute { throw CancellationException("cancelled") } }
        }
    }

    private class TestRepository : BaseRepository() {
        suspend fun execute(block: suspend () -> Unit) = safeApiCall(block)
    }
}
