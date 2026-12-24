package com.example.minimalphone

import com.example.minimalphone.domain.usecase.AggregateUsageUseCase
import com.example.minimalphone.domain.usecase.UsageEventKind.BACKGROUND
import com.example.minimalphone.domain.usecase.UsageEventKind.FOREGROUND
import com.example.minimalphone.domain.usecase.UsageEventKind.SHUTDOWN
import com.example.minimalphone.domain.usecase.UsageEventKind.UNLOCK
import com.example.minimalphone.domain.usecase.UsageEventRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class AggregateUsageUseCaseTest {
    private fun run(vararg events: UsageEventRecord) =
        AggregateUsageUseCase()(events.asSequence(), startMillis = 1_000L, endMillis = 10_000L, setOf("a", "b"))

    @Test fun `adds up sessions and ignores untracked apps`() {
        val usage = run(
            UsageEventRecord(FOREGROUND, "a", 2_000), UsageEventRecord(BACKGROUND, "a", 3_000),
            UsageEventRecord(FOREGROUND, "x", 3_000), UsageEventRecord(BACKGROUND, "x", 4_000),
            UsageEventRecord(FOREGROUND, "a", 5_000), UsageEventRecord(BACKGROUND, "a", 5_500),
            UsageEventRecord(UNLOCK, "android", 6_000),
        )
        assertEquals(mapOf("a" to 1_500L), usage.usageByPackage)
        assertEquals(1_500L, usage.totalForegroundMillis)
        assertEquals(1, usage.unlockCount)
    }

    @Test fun `counts an app still open now`() =
        assertEquals(4_000L, run(UsageEventRecord(FOREGROUND, "a", 6_000)).totalForegroundMillis)

    @Test fun `counts an app open since before midnight`() =
        assertEquals(2_000L, run(UsageEventRecord(BACKGROUND, "a", 3_000)).totalForegroundMillis)

    @Test fun `a second background event adds nothing`() = assertEquals(
        1_000L,
        run(
            UsageEventRecord(FOREGROUND, "a", 2_000), UsageEventRecord(BACKGROUND, "a", 3_000),
            UsageEventRecord(BACKGROUND, "a", 9_000),
        ).totalForegroundMillis,
    )

    @Test fun `shutdown ends open sessions`() = assertEquals(
        1_000L,
        run(UsageEventRecord(FOREGROUND, "a", 2_000), UsageEventRecord(SHUTDOWN, "android", 3_000)).totalForegroundMillis,
    )

    @Test fun `no events means no usage`() {
        val usage = run()
        assertEquals(0L, usage.totalForegroundMillis)
        assertEquals(emptyMap<String, Long>(), usage.usageByPackage)
        assertEquals(0, usage.unlockCount)
    }

    @Test fun `an event out of order never takes time away`() = assertEquals(
        0L,
        run(UsageEventRecord(FOREGROUND, "a", 5_000), UsageEventRecord(BACKGROUND, "a", 4_000)).totalForegroundMillis,
    )

    @Test fun `apps side by side are each counted in full`() = assertEquals(
        mapOf("a" to 2_000L, "b" to 2_000L),
        run(
            UsageEventRecord(FOREGROUND, "a", 2_000), UsageEventRecord(FOREGROUND, "b", 2_000),
            UsageEventRecord(BACKGROUND, "a", 4_000), UsageEventRecord(BACKGROUND, "b", 4_000),
        ).usageByPackage,
    )

    @Test fun `an app stays counted when its second screen opens before the first one pauses`() = knownBug("AUDIT-10") {
        assertEquals(
            8_000L,
            run(
                UsageEventRecord(FOREGROUND, "a", 2_000), UsageEventRecord(FOREGROUND, "a", 3_000),
                UsageEventRecord(BACKGROUND, "a", 3_001),
            ).totalForegroundMillis,
        )
    }
}
