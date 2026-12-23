package com.example.ai

import com.example.data.local.PreferencesManager
import com.example.data.model.UserSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class QuotaCheckResult(
    val allowed: Boolean,
    val snapshot: UsageSnapshot,
    val errorMessage: String? = null
)

/**
 * Manages Guest vs Authenticated session lifecycle, rate-limit tracking (honest,
 * bounded quotas persisted across app restarts), and owner-scoped IDs for memory isolation.
 */
open class UserSessionManager(
    private val preferences: PreferencesManager? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val mutex = Mutex()
    private var inMemoryHourWindowStart = 0L
    private var inMemoryHourCount = 0
    private var inMemoryDayWindowStart = 0L
    private var inMemoryDayCount = 0

    fun resolveMemoryOwnerId(session: UserSession, mode: AiMode): String {
        return when (mode) {
            AiMode.NORMAL -> when (session) {
                is UserSession.Authenticated -> "user_${session.uid}"
                is UserSession.Guest -> session.guestSessionId
                UserSession.Unauthenticated -> "unauthenticated"
            }
            AiMode.GF -> when (session) {
                is UserSession.Authenticated -> "gf_user_${session.uid}"
                is UserSession.Guest -> "gf_${session.guestSessionId}"
                UserSession.Unauthenticated -> "gf_local"
            }
        }
    }

    open suspend fun ensureGuestSession(): UserSession.Guest {
        val prefs = preferences ?: return UserSession.Guest("guest_test_session")
        val guestId = prefs.getOrCreateGuestSessionId()
        prefs.setGuestModeActive(true)
        return UserSession.Guest(guestId)
    }

    open suspend fun getUsageSnapshot(isGuest: Boolean, config: AiModelConfig): UsageSnapshot =
        mutex.withLock {
            val now = clockMillis()
            val (hStart, hCount, dStart, dCount) = loadCounters(now)
            val effectiveH = if (now - hStart >= HOUR_MS) 0 else hCount
            val effectiveD = if (now - dStart >= DAY_MS) 0 else dCount
            UsageSnapshot(
                hourlyUsed = effectiveH,
                hourlyLimit = if (isGuest) config.guestHourlyLimit else config.registeredHourlyLimit,
                dailyUsed = effectiveD,
                dailyLimit = if (isGuest) config.guestDailyLimit else config.registeredDailyLimit
            )
        }

    open suspend fun checkAndConsumeQuota(isGuest: Boolean, config: AiModelConfig): QuotaCheckResult =
        mutex.withLock {
            val now = clockMillis()
            val (hStart, hCount, dStart, dCount) = loadCounters(now)

            val newHStart = if (now - hStart >= HOUR_MS) now else hStart
            val newHCount = if (now - hStart >= HOUR_MS) 0 else hCount
            val newDStart = if (now - dStart >= DAY_MS) now else dStart
            val newDCount = if (now - dStart >= DAY_MS) 0 else dCount

            val hLimit = if (isGuest) config.guestHourlyLimit else config.registeredHourlyLimit
            val dLimit = if (isGuest) config.guestDailyLimit else config.registeredDailyLimit

            if (newHCount >= hLimit) {
                val snap = UsageSnapshot(newHCount, hLimit, newDCount, dLimit)
                val tier = if (isGuest) "guest" else "account"
                return@withLock QuotaCheckResult(
                    allowed = false,
                    snapshot = snap,
                    errorMessage = "Hourly $tier request limit reached ($hLimit/hr). Please wait a bit before sending another message."
                )
            }
            if (newDCount >= dLimit) {
                val snap = UsageSnapshot(newHCount, hLimit, newDCount, dLimit)
                val tier = if (isGuest) "guest" else "account"
                return@withLock QuotaCheckResult(
                    allowed = false,
                    snapshot = snap,
                    errorMessage = "Daily $tier request limit reached ($dLimit/day). Limits reset automatically every 24 hours."
                )
            }

            val updatedH = newHCount + 1
            val updatedD = newDCount + 1
            saveCounters(newHStart, updatedH, newDStart, updatedD)

            QuotaCheckResult(
                allowed = true,
                snapshot = UsageSnapshot(updatedH, hLimit, updatedD, dLimit)
            )
        }

    private suspend fun loadCounters(now: Long): QuotaCounters {
        val prefs = preferences
        if (prefs == null) {
            if (inMemoryHourWindowStart == 0L) inMemoryHourWindowStart = now
            if (inMemoryDayWindowStart == 0L) inMemoryDayWindowStart = now
            return QuotaCounters(
                inMemoryHourWindowStart,
                inMemoryHourCount,
                inMemoryDayWindowStart,
                inMemoryDayCount
            )
        }
        val stored = prefs.quotaCounters.first()
        return QuotaCounters(
            hourWindowStart = if (stored.hourWindowStart == 0L) now else stored.hourWindowStart,
            hourCount = stored.hourCount,
            dayWindowStart = if (stored.dayWindowStart == 0L) now else stored.dayWindowStart,
            dayCount = stored.dayCount
        )
    }

    private suspend fun saveCounters(hStart: Long, hCount: Int, dStart: Long, dCount: Int) {
        val prefs = preferences
        if (prefs == null) {
            inMemoryHourWindowStart = hStart
            inMemoryHourCount = hCount
            inMemoryDayWindowStart = dStart
            inMemoryDayCount = dCount
            return
        }
        prefs.saveQuotaCounters(hStart, hCount, dStart, dCount)
    }

    data class QuotaCounters(
        val hourWindowStart: Long,
        val hourCount: Int,
        val dayWindowStart: Long,
        val dayCount: Int
    )

    companion object {
        private const val HOUR_MS = 60L * 60L * 1000L
        private const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
