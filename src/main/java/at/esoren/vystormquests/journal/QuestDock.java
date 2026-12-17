package at.esoren.vystormquests.journal;

import at.esoren.vystormquests.QuestsRuntime;

import Vystorm.vystorm_core.quest.Quest;
import Vystorm.vystorm_core.quest.QuestInterface;
import Vystorm.vystorm_core.quest.QuestState;
import Vystorm.vystorm_core.screen.Dock;
import Vystorm.vystorm_core.screen.DockColor;
import Vystorm.vystorm_core.screen.DockLine;
import Vystorm.vystorm_core.screen.DockTile;
import Vystorm.vystorm_core.screen.DockView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * The tracked quests as a tile of Core's HUD dock (Core 0.82.0+, capability {@code hud-dock}). The tracked quest comes
 * first, then other accepted quests, at most {@value #MAX}. Each quest takes one slot (two rows): title with the current
 * stage, then the first open objective with a progress bar. A tile has a fixed size in Core, so there is one tile per
 * count ({@code tracker-1} to {@code tracker-3}); only the one that matches the player's count shows, the others return
 * an empty view. All three are linked to the journal tab, so one pin or X there moves them together. Redrawn only when a
 * quest changes. Only loaded when Core has the dock, so older Cores never see this class. Server thread only. Internal, not API.
 */
public final class QuestDock {
    public static final String CAPABILITY = "hud-dock";
    static final String TAB = "journal";
    static final int MAX = 3;
    static final int BAR = 56;

    /** One quest on the tile: title, stage text, label of the first open objective and its progress 0..1. */
    public record Entry(String title, String stage, String objective, double progress) {}

    private final QuestsRuntime plugin;
    private final Dock dock;

    public QuestDock(QuestsRuntime plugin) {
        this.plugin = plugin;
        this.dock = plugin.core.gui().dock().of(plugin.host);
        for (int count = 1; count <= MAX; count++) {
            final int wanted = count;
            dock.register(DockTile.of(tile(count), Component.text(plugin.lang.plain((Player) null, "dock-title")), count).inHubTab(TAB),
                    player -> view(plugin.dockEntries(player), wanted));
        }
    }

    static String tile(int count) { return "tracker-" + count; }

    public void update(Player player) {
        for (int count = 1; count <= MAX; count++) dock.update(player, tile(count));
    }

    public void close() {
        for (int count = 1; count <= MAX; count++) dock.unregister(tile(count));
    }

    /** The view of the tile for exactly {@code wanted} quests; empty (tile hidden) for any other count. */
    static DockView view(List<Entry> entries, int wanted) {
        if (entries.isEmpty() || Math.min(entries.size(), MAX) != wanted) return DockView.EMPTY;
        List<DockLine> lines = new ArrayList<>();
        for (Entry entry : entries.subList(0, wanted)) {
            DockLine head = DockLine.empty().then(entry.title(), DockColor.GOLD);
            if (!entry.stage().isBlank()) head = head.right(entry.stage(), DockColor.MUTED);
            lines.add(head);
            // A shorter bar than DockLine.progress gives the label ("Deliver 0/12") room in the 160 px tile.
            lines.add(entry.objective().isBlank() ? DockLine.empty() : DockLine.empty()
                    .bar(entry.progress(), entry.progress() >= 1 ? DockColor.GREEN : DockColor.AQUA, BAR)
                    .then(" " + entry.objective(), DockColor.MUTED));
        }
        return DockView.of(lines);
    }

    /** Tracked quest first, then the other accepted quests; each with its first open objective. */
    public static List<Entry> entries(QuestInterface quests, UUID player, BiFunction<Quest, Quest.Objective, String> label,
                               java.util.function.Function<Quest, String> title) {
        String tracked = quests.tracked(player);
        List<Quest> accepted = new ArrayList<>();
        for (Quest quest : quests.definitions()) {
            if (quests.state(player, quest.id()).status() != QuestState.Status.ACCEPTED) continue;
            if (quest.id().equals(tracked)) accepted.add(0, quest);
            else accepted.add(quest);
        }
        List<Entry> out = new ArrayList<>();
        for (Quest quest : accepted) {
            if (out.size() == MAX) break;
            var state = quests.state(player, quest.id());
            var stage = quest.stage(state.stageId());
            if (stage == null) continue;
            String objective = "";
            double progress = 0;
            for (int i = 0; i < stage.objectives().size(); i++) {
                var o = stage.objectives().get(i);
                int value = i < state.progress().size() ? state.progress().get(i) : 0;
                if (value >= o.amount()) continue;
                objective = label.apply(quest, o) + " " + value + "/" + o.amount();
                progress = o.amount() <= 0 ? 0 : (double) value / o.amount();
                break;
            }
            out.add(new Entry(title.apply(quest), stage.hidden() ? "" : stage.text(), objective, progress));
        }
        return out;
    }
}
