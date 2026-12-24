package com.example.minimalphone

import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.data.datasource.HistoryDataSource
import com.example.minimalphone.data.repository.StatsRepositoryImpl
import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.UsageSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The repository together with its real DataStore file. */
@RunWith(RobolectricTestRunner::class)
class StatsRepositoryTest {
    private val usage = FakeUsageRepository()
    private val source = HistoryDataSource(ApplicationProvider.getApplicationContext())
    private val stats = StatsRepositoryImpl(source, usage)
    private val today = LocalDate.now()
    private fun history() = runBlocking { stats.observeHistory().first() }

    @Test fun `history is empty before anything is recorded`() = assertEquals(emptyList<DailyRecord>(), history())

    @Test fun `the first record keeps only past days that had any use, without a limit`() = runBlocking {
        usage.byDate[today.minusDays(2)] = usageOf("a" to 40)
        stats.record(usageOf("a" to 10), limitMinutes = 60)
        assertEquals(
            listOf(DailyRecord(today.minusDays(2), 40, 0, null), DailyRecord(today, 10, 0, 60)),
            history(),
        )
    }

    @Test fun `recording again the same day replaces that day and reads no older days`() = runBlocking {
        stats.record(usageOf("a" to 10), 60)
        val queries = usage.queries
        stats.record(usageOf("a" to 25), 90)
        assertEquals(listOf(DailyRecord(today, 25, 0, 90)), history())
        assertEquals(queries, usage.queries)
    }

    @Test fun `a new day never lowers a total that was already saved`() = runBlocking {
        val yesterday = today.minusDays(1)
        source.save(listOf(DailyRecord(yesterday, 100, 20, 60)))
        usage.byDate[yesterday] = UsageSnapshot(30 * 60_000L, emptyMap(), 25)
        stats.record(usageOf("a" to 1), 60)
        assertEquals(DailyRecord(yesterday, 100, 25, 60), history().first { it.date == yesterday })
    }

    @Test fun `days missed since tracking began are filled in with the limit`() = runBlocking {
        source.save(listOf(DailyRecord(today.minusDays(3), 10, 1, 60)))
        usage.byDate[today.minusDays(1)] = usageOf("a" to 50)
        stats.record(usageOf("a" to 1), 45)
        val byDate = history().associateBy { it.date }
        assertEquals(DailyRecord(today.minusDays(1), 50, 0, 45), byDate[today.minusDays(1)])
        assertEquals(DailyRecord(today.minusDays(2), 0, 0, 45), byDate[today.minusDays(2)])
    }

    @Test fun `only the latest 365 days are kept, oldest first`() = runBlocking {
        source.save((0L until 400L).map { DailyRecord(today.minusDays(it), 1, 1, 60) })
        assertEquals(365, history().size)
        assertEquals(today.minusDays(364), history().first().date)
        assertEquals(today, history().last().date)
    }

    @Test fun `the week adds up each app over seven days and leaves out the eighth`() = runBlocking {
        usage.today = usageOf("a" to 1)
        usage.byDate[today.minusDays(6)] = usageOf("a" to 2, "b" to 3)
        usage.byDate[today.minusDays(7)] = usageOf("a" to 100)
        assertEquals(mapOf("a" to 3 * 60_000L, "b" to 3 * 60_000L), stats.queryWeekByPackage())
    }
}
