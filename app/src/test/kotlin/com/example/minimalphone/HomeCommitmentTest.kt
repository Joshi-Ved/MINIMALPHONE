package com.example.minimalphone

import com.example.minimalphone.domain.usecase.HomeCommitment
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCommitmentTest {
    @Test
    fun `lasts exactly one day from when it was chosen`() {
        val since = 1_000_000L
        assertTrue(HomeCommitment.isActive(since, since))
        assertTrue(HomeCommitment.isActive(since, HomeCommitment.endsAt(since) - 1))
        assertFalse(HomeCommitment.isActive(since, HomeCommitment.endsAt(since)))
        assertFalse(HomeCommitment.isActive(null, since))
        assertFalse("the clock was set back", HomeCommitment.isActive(since, since - 1))
    }
}
