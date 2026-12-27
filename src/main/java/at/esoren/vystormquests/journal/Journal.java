package at.esoren.vystormquests.journal;

import at.esoren.vystormquests.QuestsRuntime;

import Vystorm.vystorm_core.hub.HubCanvas;
import Vystorm.vystorm_core.quest.*;
import static Vystorm.vystorm_core.quest.QuestState.Status.*;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** The quest journal tab: the hub draws the same controls on its screen and chest canvases. Server thread only (Folia: the player's thread). Internal, not API. */
public final class Journal {
    private static final class View {
        Location board;
        String selected = "";
        boolean confirm;
        int page;
        int objectivePage;
    }
    private final QuestsRuntime plugin;
    private final Map<UUID,View> views = new java.util.concurrent.ConcurrentHashMap<>();
    public Journal(QuestsRuntime plugin) { this.plugin = plugin; }
    public void begin(Player p, Location board) { var view = new View(); view.board = board; views.put(p.getUniqueId(),view); }
    public void forget(Player p) { views.remove(p.getUniqueId()); }
    public String title(Player p, Quest q) {
        return q.title().startsWith("@") ? plugin.lang.plain(p,q.title().substring(1)) : q.title();
    }
    private Component label(Player p,String key,Object... values) { return plugin.lang.component(p,key,values); }
    private void button(HubCanvas c,int x,int y,Component name,Player p,Runnable action) {
        c.button(x,y,name,() -> { action.run(); plugin.refresh(p); });
    }
    private boolean atBoard(Player p, View view) {
        return view.board != null && view.board.getWorld() == p.getWorld()
                && view.board.distanceSquared(p.getLocation()) <= 36 && plugin.isBoard(view.board);
    }
    /** At the board the journal was opened from, or anywhere while the server has no board at all. */
    private boolean canHandIn(Player p, View view) { return plugin.boardless() || atBoard(p,view); }
    public void render(HubCanvas c, Player p) {
        View view = views.computeIfAbsent(p.getUniqueId(),id -> new View());
        var quests = plugin.core.quests();
        var all = quests.definitions();
        var selected = all.stream().filter(q -> q.id().equals(view.selected)).findFirst();
        if (selected.isPresent()) { detail(c,p,view,selected.get()); return; }
        var visible = new ArrayList<>(all.stream().filter(q -> quests.state(p.getUniqueId(),q.id()).status() != UNAVAILABLE)
                .sorted(Comparator.comparing((Quest q) -> quests.state(p.getUniqueId(),q.id()).status() != ACCEPTED)
                        .thenComparing(Quest::id)).map(Quest::id).toList());
        for (String id : quests.parked(p.getUniqueId())) if (!visible.contains(id)) visible.add(id);
        int rows = c.height()-1;
        view.page = Math.min(view.page,Math.max(0,(visible.size()-1)/rows));
        int start = view.page*rows;
        if (visible.isEmpty()) c.label(0,0,label(p,"empty"));
        for (int i = start; i < Math.min(start+rows,visible.size()); i++) {
            String id = visible.get(i);
            Quest q = all.stream().filter(entry -> entry.id().equals(id)).findFirst().orElse(null);
            if (q == null) {
                c.label(0,i-start,Component.text(id));
                c.label(2,i-start,label(p,"parked"));
                continue;
            }
            var state = quests.state(p.getUniqueId(),q.id());
            button(c,0,i-start,Component.text(title(p,q)),p,() -> {
                view.selected = q.id(); view.confirm = false; view.objectivePage = 0;
            });
            // one line "Daily · Active": a lone kind word between a long title and the status was cut to "Repe…" on screens
            c.label(2,i-start,joined(label(p,q.kind().name().toLowerCase(Locale.ROOT)),statusLabel(p,q,state)));
        }
        if (p.hasPermission("vystormquests.admin"))
            c.button(c.width()-1,rows,label(p,"edit"),() -> plugin.core.settings().config().open(p,plugin.getName()));
        if (view.page > 0) button(c,0,rows,label(p,"previous"),p,() -> view.page--);
        if (start+rows < visible.size()) button(c,2,rows,label(p,"next"),p,() -> view.page++);
        if (quests.rules().rerolls()) button(c,4,rows,label(p,"reroll"),p,() -> {
            boolean rolled = quests.reroll(p);
            plugin.lang.send(p,rolled ? "rolled" : "no-reroll");
        });
    }
    private void detail(HubCanvas c,Player p,View view,Quest q) {
        var quests = plugin.core.quests();
        var state = quests.state(p.getUniqueId(),q.id());
        var stage = q.stage(state.stageId());
        boolean revealed = state.status() != PARKED && stage != null && (!stage.hidden() || state.status() == ACCEPTED || state.status() == COMPLETED);
        String heading = title(p,q);
        if (revealed && !stage.text().isEmpty()) heading += " · " + stage.text();
        if (revealed && !stage.marker().isEmpty()) heading += " · " + stage.marker();
        if (revealed && stage.required() < stage.objectives().size())
            heading += " · " + plugin.lang.plain(p,"required","count",stage.required(),"total",stage.objectives().size());
        if (state.status() == ACCEPTED && state.deadline() > 0)
            heading += " · " + Math.max(0,state.deadline()-java.time.Instant.now().getEpochSecond())+" s";
        String again = again(p,q,state);
        if (again != null) heading += " · " + again;
        c.label(0,0,Component.text(heading));
        int footer = c.height()-1;
        int rows = footer-2;
        var objectives = revealed ? stage.objectives() : List.<Quest.Objective>of();
        var choices = state.choices();
        int count = choices.isEmpty() ? objectives.size() : choices.size();
        view.objectivePage = Math.min(view.objectivePage, Math.max(0,(count-1)/rows));
        int start = view.objectivePage*rows;
        for (int i = start; i < Math.min(start+rows,count); i++) {
            if (!choices.isEmpty()) {
                String choice = choices.get(i);
                var dest = q.stage(choice);
                button(c,0,i-start+1,Component.text(dest.hidden() || dest.text().isBlank() ? choice : dest.text()),p,
                        () -> quests.choose(p,q.id(),state.stageId(),choice));
                continue;
            }
            var objective = objectives.get(i);
            c.label(0,i-start+1,Component.text(progress(p,objective,state.progress().get(i))));
            if (state.status() == ACCEPTED && Set.of("deliver","collect").contains(objective.type()) && canHandIn(p,view)) {
                final int index = i;
                button(c,4,i-start+1,label(p,"turn-in"),p,() -> {
                    var current = quests.state(p.getUniqueId(),q.id());
                    if (canHandIn(p,view) && current.version() == state.version() && current.stageId().equals(state.stageId()))
                        quests.turnIn(p,q.id(),index);
                });
            }
        }
        int nav = footer-1;
        if (start > 0) button(c,0,nav,label(p,"previous"),p,() -> view.objectivePage--);
        if (start+rows < count) button(c,2,nav,label(p,"next"),p,() -> view.objectivePage++);
        var reward = revealed && !stage.reward().equals(Quest.Reward.EMPTY) ? stage.reward() : q.reward();
        var rewards = new ArrayList<String>();
        if (reward.experience() > 0) rewards.add(plugin.lang.plain(p,"xp","amount",reward.experience()));
        if (reward.money() > 0) rewards.add(plugin.lang.plain(p,"money","amount",reward.money()));
        reward.items().forEach((item,amount) -> rewards.add(amount + " × " + item.name()));
        if (!reward.commands().isEmpty()) rewards.add(plugin.lang.plain(p,"bonus"));
        if (!rewards.isEmpty()) c.label(4,nav,Component.text(String.join(", ",rewards)));
        button(c,0,footer,label(p,"back"),p,() -> view.selected = "");
        if (state.status() == OFFERED || state.status() == FAILED) button(c,2,footer,label(p,"accept"),p,() -> {
            if (!quests.accept(p,q.id())) plugin.lang.send(p,"limit");
        });
        if (state.status() == ACCEPTED) {
            boolean tracked = quests.tracked(p.getUniqueId()).equals(q.id());
            button(c,2,footer,label(p,tracked ? "untrack" : "track"),p,() -> quests.track(p,tracked ? "" : q.id()));
            button(c,4,footer,label(p,view.confirm ? "confirm" : "abandon"),p,() -> {
                if (view.confirm) { quests.abandon(p,q.id()); view.selected = ""; }
                view.confirm = !view.confirm;
            });
        }
    }
    /** "Daily · Active": kind and status in one list cell. */
    static Component joined(Component kind, Component status) {
        if (kind == null) return status;
        return status == null ? kind : Component.empty().append(kind).append(Component.text(" · ")).append(status);
    }
    /** The status word, or "again in 42 min" for finished work that comes back. */
    private Component statusLabel(Player p, Quest q, QuestState state) {
        String again = again(p,q,state);
        return again == null ? label(p,state.status().name().toLowerCase(Locale.ROOT)) : Component.text(again);
    }
    /** "Again in 42 min" (repeatable on cooldown) or "Done · new in 5 h 3 min" (finished daily or weekly), else null. */
    String again(Player p, Quest q, QuestState state) {
        long seconds = Availability.secondsUntil(q.kind(),q.cooldownSeconds(),state.status(),state.completedAt(),plugin.core.quests().rules(),java.time.Instant.now());
        if (seconds < 0) return null;
        Object[] parts = Availability.parts(seconds);
        String time = plugin.lang.plain(p,(String) parts[0],Arrays.copyOfRange(parts,1,parts.length));
        return plugin.lang.plain(p,state.status() == COOLDOWN ? "again-in" : "new-in","time",time);
    }
    private String progress(Player p, Quest.Objective o,int value) {
        return verb(p,o) + "  " + value + "/" + o.amount();
    }
    /** "Defeat zombie": the objective's verb and target. */
    String verb(Player p, Quest.Objective o) {
        // work places: "mill/WHEAT" reads as "mill: wheat"
        return action(p,o) + " " + (o.type().startsWith("vystormquests:work-") ? o.target().replace("/",": ").toLowerCase(Locale.ROOT) : o.target());
    }
    /** "Defeat": only the objective's verb (the narrow HUD tile has no room for the target). */
    public String action(Player p, Quest.Objective o) {
        String key = "obj-"+o.type().replace("vystormquests:","");
        return plugin.lang.has(key) ? plugin.lang.plain(p,key) : o.type();
    }
    public void showTracked(Player p) {
        var quests = plugin.core.quests();
        var id = quests.tracked(p.getUniqueId());
        if (id.isEmpty()) return;
        quests.definitions().stream().filter(q -> q.id().equals(id)).findFirst().ifPresent(q -> {
            var state = quests.state(p.getUniqueId(),id);
            var stage = q.stage(state.stageId());
            if (stage == null || state.status() != ACCEPTED) return;
            for (int i = 0; i < stage.objectives().size(); i++) {
                var o = stage.objectives().get(i);
                if (state.progress().get(i) >= o.amount()) continue;
                plugin.lang.actionBar(p,"tracked","quest",title(p,q),"progress",progress(p,o,state.progress().get(i)));
                break;
            }
        });
    }
}
