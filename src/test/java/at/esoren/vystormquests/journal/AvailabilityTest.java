package at.esoren.vystormquests.journal;

import Vystorm.vystorm_core.quest.Quest;
import Vystorm.vystorm_core.quest.QuestRules;
import Vystorm.vystorm_core.quest.QuestState;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class AvailabilityTest {
    private static final QuestRules UTC4 = new QuestRules(5, 2, 1, false, ZoneId.of("UTC"), LocalTime.of(4, 0), true, true);

    @Test
    void aRepeatableOnCooldownCountsFromItsCompletion() {
        Instant now = Instant.parse("2026-12-14T10:00:00Z");
        long done = now.getEpochSecond() - 600;
        assertEquals(3000, Availability.secondsUntil(Quest.Kind.REPEATABLE, 3600, QuestState.Status.COOLDOWN, done, UTC4, now));
        assertEquals(0, Availability.secondsUntil(Quest.Kind.REPEATABLE, 60, QuestState.Status.COOLDOWN, done, UTC4, now));
    }

    @Test
    void aFinishedDailyComesBackAtTheNextReset() {
        Instant now = Instant.parse("2026-12-14T10:00:00Z");
        // next 04:00 UTC is tomorrow, 18 hours away
        assertEquals(18 * 3600, Availability.secondsUntil(Quest.Kind.DAILY, 0, QuestState.Status.COMPLETED, now.getEpochSecond(), UTC4, now));
        // before the reset of the day it is the same day's 04:00
        Instant early = Instant.parse("2026-12-14T03:30:00Z");
        assertEquals(1800, Availability.secondsUntil(Quest.Kind.DAILY, 0, QuestState.Status.COMPLETED, early.getEpochSecond(), UTC4, early));
    }

    @Test
    void aFinishedWeeklyComesBackOnMondaysReset() {
        // 2026-12-14 is a Monday; after its 04:00 the next week starts on Monday 2026-12-21 04:00
        Instant now = Instant.parse("2026-12-14T10:00:00Z");
        Instant next = Availability.nextPeriod(Quest.Kind.WEEKLY, UTC4, now);
        assertEquals(Instant.parse("2026-12-21T04:00:00Z"), next);
        assertEquals(UTC4.period(now, Quest.Kind.WEEKLY).plusWeeks(1), UTC4.period(next, Quest.Kind.WEEKLY));
    }

    @Test
    void workThatDoesNotComeBackShowsNoTime() {
        Instant now = Instant.parse("2026-12-14T10:00:00Z");
        assertEquals(-1, Availability.secondsUntil(Quest.Kind.ONCE, 0, QuestState.Status.COMPLETED, 0, UTC4, now));
        assertEquals(-1, Availability.secondsUntil(Quest.Kind.DAILY, 0, QuestState.Status.ACCEPTED, 0, UTC4, now));
        assertEquals(-1, Availability.secondsUntil(Quest.Kind.REPEATABLE, 3600, QuestState.Status.OFFERED, 0, UTC4, now));
    }

    @Test
    void durationsReadAsDaysHoursOrMinutes() {
        assertArrayEquals(new Object[]{"time-minutes", "minutes", 1L}, Availability.parts(5));
        assertArrayEquals(new Object[]{"time-minutes", "minutes", 42L}, Availability.parts(42 * 60));
        assertArrayEquals(new Object[]{"time-hours", "hours", 18L, "minutes", 0L}, Availability.parts(18 * 3600));
        assertArrayEquals(new Object[]{"time-days", "days", 6L, "hours", 18L}, Availability.parts(6 * 86400 + 18 * 3600));
    }
}
