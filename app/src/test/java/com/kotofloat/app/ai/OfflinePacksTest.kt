package com.kotofloat.app.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class OfflinePacksTest {
    private val languages = listOf("ja" to "日语", "zh" to "中文")
    private val installed = mutableSetOf<String>()

    @Test fun retryOnlyDownloadsMissingPack() = runBlocking {
        val first = prepareLanguagePacks(languages, {}, installed::contains) { tag ->
            if (tag == "zh") error("network")
            installed.add(tag)
        }
        assertTrue(first.exceptionOrNull()!!.message!!.contains("中文"))
        val fetched = mutableListOf<String>()
        val retry = prepareLanguagePacks(languages, {}, installed::contains) { tag ->
            fetched.add(tag)
            installed.add(tag)
        }
        assertTrue(retry.isSuccess)
        assertEquals(listOf("zh"), fetched)
        assertTrue(prepareLanguagePacks(languages, {}, installed::contains) { fail() }.isSuccess)
    }

    @Test fun verifiesInstallationAfterDownload() = runBlocking {
        val result = prepareLanguagePacks(languages, {}, installed::contains) { }
        assertTrue(result.exceptionOrNull()!!.message!!.contains("校验"))
    }

    @Test fun stalledDownloadReportsTimeout() = runBlocking {
        val result = prepareLanguagePacks(languages, {}, installed::contains, 50) { delay(5_000) }
        assertTrue(result.exceptionOrNull()!!.message!!.contains("超时"))
    }

    @Test(expected = CancellationException::class)
    fun propagatesCancellation() {
        runBlocking {
            prepareLanguagePacks(languages, {}, installed::contains) { throw CancellationException() }
        }
    }
}
