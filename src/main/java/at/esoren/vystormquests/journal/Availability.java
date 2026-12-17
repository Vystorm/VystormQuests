package at.esoren.vystormquests.journal;

import Vystorm.vystorm_core.quest.Quest;
import Vystorm.vystorm_core.quest.QuestRules;
import Vystorm.vystorm_core.quest.QuestState;
import java.time.Instant;
import java.time.ZonedDateTime;

/**
 * When a finished quest can be done again, so the journal shows "again in 42 min" instead of a plain "Completed" for
 * work that comes back. Pure: Core decides the status, this only reads the same rules (cooldown, reset time and zone).
 */
final class Availability {
    private Availability() {}

    /**
     * Seconds until the quest is offered again, or -1 when it does not come back (one-time quests, quests not
     * finished): a repeatable quest on cooldown counts from its completion, a finished daily or weekly quest until the
     * next period of {@link QuestRules#period} begins.
     */
    static long secondsUntil(Quest.Kind kind, long cooldownSeconds, QuestState.Status status, long completedAt, QuestRules rules, Instant now) {
        if (kind == Quest.Kind.REPEATABLE && status == QuestState.Status.COOLDOWN)
            return Math.max(0, completedAt + cooldownSeconds - now.getEpochSecond());
        if ((kind == Quest.Kind.DAILY || kind == Quest.Kind.WEEKLY) && status == QuestState.Status.COMPLETED && rules != null) {
            Instant next = nextPeriod(kind, rules, now);
            return next == null ? -1 : Math.max(0, next.getEpochSecond() - now.getEpochSecond());
        }
        return -1;
    }

    /** The first reset moment after {@code now} that starts a new period (a day, or a week for weekly quests). */
    static Instant nextPeriod(Quest.Kind kind, QuestRules rules, Instant now) {
        var current = rules.period(now, kind);
        ZonedDateTime candidate = now.atZone(rules.zone()).with(rules.reset());
        if (!candidate.toInstant().isAfter(now)) candidate = candidate.plusDays(1);
        for (int i = 0; i < 8; i++, candidate = candidate.plusDays(1)) {
            Instant at = candidate.toInstant();
            if (!rules.period(at, kind).equals(current)) return at;
        }
        return null;
    }

    /** The language key and values of a duration: days and hours, hours and minutes, or minutes (at least 1). */
    static Object[] parts(long seconds) {
        long minutes = Math.max(1, (seconds + 59) / 60);
        if (minutes >= 24 * 60) return new Object[]{"time-days", "days", minutes / (24 * 60), "hours", minutes % (24 * 60) / 60};
        if (minutes >= 60) return new Object[]{"time-hours", "hours", minutes / 60, "minutes", minutes % 60};
        return new Object[]{"time-minutes", "minutes", minutes};
    }
}
