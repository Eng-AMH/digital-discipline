package app.kerno.digitaldiscipline.enforcement

import app.kerno.digitaldiscipline.data.local.CachedAppLimit
import app.kerno.digitaldiscipline.data.local.CachedFocusSession
import app.kerno.digitaldiscipline.data.local.CachedPolicyEntity
import app.kerno.digitaldiscipline.data.local.PolicyCacheDao
import app.kerno.digitaldiscipline.data.local.UnlockGrants
import app.kerno.digitaldiscipline.data.local.UsageSessionEntity
import app.kerno.digitaldiscipline.data.local.UsageTrackingDao
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePolicyDao(var policy: CachedPolicyEntity?) : PolicyCacheDao {
    override suspend fun getCurrentPolicy() = policy
    override suspend fun upsertPolicy(policy: CachedPolicyEntity) { this.policy = policy }
}

private class FakeUsageDao(private val minutes: Int) : UsageTrackingDao {
    override suspend fun insertSession(session: UsageSessionEntity) {}
    override suspend fun getMinutesUsedTodayRaw(packageName: String, date: String) = minutes
    override suspend fun getUnsyncedSessions(limit: Int) = emptyList<UsageSessionEntity>()
    override suspend fun markSynced(ids: List<String>) {}
}

private class FakeGrants(private val granted: Set<String> = emptySet()) : UnlockGrants {
    override suspend fun grant(packageName: String, untilEpochMillis: Long) {}
    override suspend fun isGranted(packageName: String, nowEpochMillis: Long) = packageName in granted
}

class PolicyEnforcementEngineTest {

    private fun policy(
        validForMillis: Long = 60 * 60 * 1000L,
        limits: List<CachedAppLimit> = emptyList(),
        focus: CachedFocusSession? = null
    ): CachedPolicyEntity {
        val now = Instant.now().toEpochMilli()
        return CachedPolicyEntity(
            issuedAtEpochMillis = now,
            validUntilEpochMillis = now + validForMillis,
            appLimits = limits,
            websiteLimits = emptyList(),
            schedules = emptyList(),
            activeFocusSession = focus
        )
    }

    private fun engine(policy: CachedPolicyEntity?, usedMinutes: Int = 0, granted: Set<String> = emptySet()) =
        PolicyEnforcementEngine(FakePolicyDao(policy), FakeUsageDao(usedMinutes), FakeGrants(granted))

    @Test
    fun allowsEverythingWhenNoPolicyIsCached() = runTest {
        assertEquals(EnforcementDecision.Allow, engine(null).evaluateForegroundApp("com.example.app"))
    }

    @Test
    fun blocksAppOverItsDailyLimit() = runTest {
        val limits = listOf(CachedAppLimit("com.example.app", "Example", 30))
        val decision = engine(policy(limits = limits), usedMinutes = 31).evaluateForegroundApp("com.example.app")
        assertTrue(decision is EnforcementDecision.Block)
        decision as EnforcementDecision.Block
        assertEquals(BlockReason.DAILY_LIMIT, decision.reason)
        assertEquals(30, decision.limitMinutes)
        assertEquals(31, decision.usedMinutes)
    }

    @Test
    fun allowsAppUnderItsDailyLimit() = runTest {
        val limits = listOf(CachedAppLimit("com.example.app", "Example", 30))
        assertEquals(
            EnforcementDecision.Allow,
            engine(policy(limits = limits), usedMinutes = 10).evaluateForegroundApp("com.example.app")
        )
    }

    @Test
    fun focusSessionBlocksAppsThatAreNotAllowed() = runTest {
        val focus = CachedFocusSession("f1", 25, allowedPackages = listOf("com.notes"), blockedPackages = emptyList())
        val e = engine(policy(focus = focus))
        assertEquals(EnforcementDecision.Allow, e.evaluateForegroundApp("com.notes"))
        val blocked = e.evaluateForegroundApp("com.game")
        assertTrue(blocked is EnforcementDecision.Block)
        assertEquals(BlockReason.FOCUS_SESSION, (blocked as EnforcementDecision.Block).reason)
    }

    @Test
    fun failsOpenOnceTheExpiredPolicyIsPastItsGracePeriod() = runTest {
        val limits = listOf(CachedAppLimit("com.example.app", "Example", 1))
        val longExpired = -(CachedPolicyEntity.GRACE_PERIOD_HOURS + 1) * 60 * 60 * 1000L
        assertEquals(
            EnforcementDecision.Allow,
            engine(policy(validForMillis = longExpired, limits = limits), usedMinutes = 99)
                .evaluateForegroundApp("com.example.app")
        )
    }

    @Test
    fun anActiveUnlockGrantAllowsAnAppThatIsOverItsLimit() = runTest {
        val limits = listOf(CachedAppLimit("com.example.app", "Example", 5))
        assertEquals(
            EnforcementDecision.Allow,
            engine(policy(limits = limits), usedMinutes = 60, granted = setOf("com.example.app"))
                .evaluateForegroundApp("com.example.app")
        )
    }
}
