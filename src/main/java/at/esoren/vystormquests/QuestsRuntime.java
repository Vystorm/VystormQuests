package at.esoren.vystormquests;

import at.esoren.vystormquests.journal.Journal;
import at.esoren.vystormquests.journal.QuestDock;
import at.esoren.vystormquests.journal.QuestBoards;
import at.esoren.vystormquests.catalog.QuestCatalog;
import at.esoren.vystormquests.work.WorkQuests;
import at.esoren.vystormquests.ranking.CompletedQuests;

import Vystorm.vystorm_core.API;
import Vystorm.vystorm_core.CoreApi;
import Vystorm.vystorm_core.commands.CommandSpec;
import Vystorm.vystorm_core.hub.HubTab;
import Vystorm.vystorm_core.lang.Lang;
import Vystorm.vystorm_core.quest.*;
import Vystorm.vystorm_core.schedule.TaskGroup;
import static Vystorm.vystorm_core._coreMethods.eventRegulator.EventStage.*;
import java.time.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Sign;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Everything Vystorm Quests does once Core passed the version gate in {@link QuestsPlugin}: quest catalog, journal hub
 * tab, quest boards, work places, the completed-quests ranking and the {@code /quests} command. Server thread unless a
 * method says otherwise (Folia: player work runs on the player's thread through the task group).
 *
 * <p>Internal, not API.
 */
public final class QuestsRuntime {
    /** The Bukkit plugin this runtime acts for (registrations, config, data folder, logger). */
    public final JavaPlugin host;
    public API core;
    public Lang lang;
    private final Map<UUID,Set<String>> parked = new java.util.concurrent.ConcurrentHashMap<>();
    private Journal journal;
    private TaskGroup tasks;
    private NamespacedKey boardKey;
    private String tab;
    private volatile boolean trackedLine;
    /** The HUD dock tile; null on Cores without {@code hud-dock}. */
    private QuestDock dock;
    private QuestRules previousRules;
    private QuestRules appliedRules;
    /** config.yml quests.enabled (missing = on): off registers no quests and leaves boards as plain signs. */
    private volatile boolean enabled = true;
    static final String SWITCH = "quests.enabled", WORK = "work-places", RANKINGS = "rankings";
    /** Quests at work places of other plugins; null on Cores without {@code work-places} (before 0.88.2). */
    private WorkQuests work;
    private final CompletedQuests completed = new CompletedQuests();
    private java.nio.file.Path completedFile;
    /** Known quest boards; none at all lets the journal hand in deliveries (a fresh server has no board). */
    private final QuestBoards boards = new QuestBoards();
    private java.nio.file.Path boardsFile;
    /** Chunks are searched for older boards only while none is known; off on servers without Paper's chunk filter. */
    private volatile boolean boardSearch = true;
    /** Work quests of the catalog that have a place right now; a change registers the catalog again. */
    private volatile Set<String> workable = Set.of();   // Folia: read on player threads
    private volatile List<Quest> workCatalog = List.of();

    QuestsRuntime(JavaPlugin host) { this.host = host; }

    /** The plugin name (settings menu, logs). */
    public String getName() { return host.getName(); }

    /** Starts every part; called once by {@link QuestsPlugin#onEnable()} after the version gate. */
    void enable() {
        core = CoreApi.api().orElseThrow();
        host.saveDefaultConfig();
        var starterFiles = installStarters();
        previousRules = core.quests().rules();
        try { if (CoreApi.has("work-places")) work = new WorkQuests(core.offers(),core.quests()); }
        catch (LinkageError older) { work = null; }
        completedFile = host.getDataFolder().toPath().resolve("completed.yml");
        completed.load(completedFile,message -> host.getLogger().severe(message));
        boardsFile = host.getDataFolder().toPath().resolve("boards.yml");
        boards.load(boardsFile,message -> host.getLogger().severe(message));
        lang = core.lang().register(host);
        reloadCatalog();
        core.command().register(host,lang,commandSpec(this));
        if (work != null) core.offers().uses(host,Vystorm.vystorm_core.offer.WorkPlaces.CONTRACT,lang.ref("work-places"),() -> enabled && host.getConfig().getBoolean(WORK,true));
        tasks = core.tasks().of(host,"journal");
        journal = new Journal(this);
        tab = core.gui().hub().tab(host, HubTab.localized("journal",p -> lang.component(p,"journal"),50,
                p -> p.hasPermission("vystormquests.play"), journal::render));
        try {
            if (CoreApi.has(QuestDock.CAPABILITY)) dock = new QuestDock(this);
        } catch (RuntimeException | LinkageError older) { dock = null; }
        var settings = core.settings().config();
        settings.register(host,"config.yml",this::reloadCatalog);
        settings.register(host,"quests.yml",this::reloadCatalog,false);
        for (String file : starterFiles) settings.register(host,file,this::reloadCatalog,false);
        settings.feature(host,SWITCH,lang.ref("quests-enabled"),lang.ref("quests-enabled-desc"));
        for (String key : List.of("personal-rotation","daily-reroll","party-share","tracked-line",WORK,RANKINGS))
            settings.feature(host,key,lang.ref(key),lang.ref(key+"-desc"));
        boardKey = new NamespacedKey(host,"board");
        var stages = core.priority().stages();
        stages.handle(host,SignChangeEvent.class,OBSERVE,e -> {
            if (e.getSide() != org.bukkit.block.sign.Side.FRONT) return;
            boolean marked = "[quests]".equalsIgnoreCase(e.getLine(0)) && e.getPlayer().hasPermission("vystormquests.admin");
            var block = e.getBlock();
            if (!marked && !isBoard(block.getLocation())) return;
            tasks.regionLater(block.getLocation(), 1, () -> {
                if (!(block.getState() instanceof Sign sign)) return;
                if (marked && "[quests]".equalsIgnoreCase(sign.getLine(0))) {
                    sign.getPersistentDataContainer().set(boardKey,PersistentDataType.BYTE,(byte)1);
                    boards.add(block.getLocation());
                } else {
                    sign.getPersistentDataContainer().remove(boardKey);
                    boards.remove(block.getLocation());
                }
                sign.update();
            });
        });
        stages.handle(host,PlayerInteractEvent.class,ACT,e -> {
            if (!enabled || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null ||
                    !e.getPlayer().hasPermission("vystormquests.play") || !isBoard(e.getClickedBlock().getLocation())) return;
            e.setCancelled(true);
            boards.add(e.getClickedBlock().getLocation());   // boards made before boards.yml existed
            open(e.getPlayer(),e.getClickedBlock().getLocation());
        });
        stages.handle(host,BlockBreakEvent.class,OBSERVE,e -> {
            var location = e.getBlock().getLocation();
            if (signs.test(e.getBlock().getType()) && isBoard(location)) boards.remove(location);
        });
        stages.handle(host,org.bukkit.event.world.ChunkLoadEvent.class,OBSERVE,e -> findBoards(e.getChunk()));
        if (!Vystorm.vystorm_core.schedule.TaskGroup.regionThreaded())
            tasks.later(1,() -> { for (World world : Bukkit.getWorlds()) for (Chunk chunk : world.getLoadedChunks()) findBoards(chunk); });
        if (work != null) {
            stages.handle(host,PlayerInteractEvent.class,ACT,e -> {
                if (workable.isEmpty() || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null ||
                        !e.getPlayer().hasPermission("vystormquests.play") || !work.deliver(e.getPlayer(),e.getClickedBlock())) return;
                e.setCancelled(true);
                e.getPlayer().playSound(e.getClickedBlock().getLocation(),"minecraft:item.bundle.insert",0.8f,1f);
                refresh(e.getPlayer());
            });
            tasks.timer(20,WorkQuests.HELP_SECONDS*20L,() -> {
                if (!workCatalog.isEmpty() && !workable(workCatalog).equals(workable)) reloadCatalog();
                // Folia: each player on his own thread (location, quest progress)
                if (!workable.isEmpty()) tasks.eachPlayer(player -> work.help(List.of(player)));
            });
        }
        tasks.timer(600,600,this::saveCompleted);
        stages.handle(host,PlayerQuitEvent.class,OBSERVE,e -> { journal.forget(e.getPlayer()); parked.remove(e.getPlayer().getUniqueId()); });
        stages.handle(host,QuestChangeEvent.class,OBSERVE,e -> {
            if (e.state().status() == QuestState.Status.COMPLETED) {
                completed.add(e.getPlayer().getUniqueId(),e.getPlayer().getName());
                lang.send(e.getPlayer(),"finished","quest",journal.title(e.getPlayer(),e.quest()));
                e.getPlayer().playSound(e.getPlayer().getLocation(),Sound.ENTITY_PLAYER_LEVELUP,0.5f,1.3f);
            }
            core.gui().hub().refresh(e.getPlayer(),tab);
            refreshDock(e.getPlayer());
        });
        // Folia: the global timer only hands each player to his own thread.
        tasks.timer(20,40,() -> tasks.eachPlayer(player -> {
            {
                UUID id = player.getUniqueId();
                Set<String> current = Set.copyOf(core.quests().parked(id));
                for (String quest : current) if (!parked.getOrDefault(id,Set.of()).contains(quest))
                    lang.send(player,"parked-notice","quest",quest);
                parked.put(id,current);
                if (trackedLine) journal.showTracked(player);
            }
        }));
    }
    private List<String> installStarters() {
        var folder = host.getDataFolder().toPath();
        var legacy = folder.resolve("quests.yml");
        boolean install = !java.nio.file.Files.exists(legacy);
        var editorFiles = new ArrayList<String>();
        try (var stream = Objects.requireNonNull(host.getResource("quests.yml"));
             var reader = new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)) {
            var yaml = new org.bukkit.configuration.file.YamlConfiguration();
            yaml.load(reader);
            for (var quest : QuestCatalog.read(yaml)) {
                String file = "quests/"+quest.id().substring("quests:".length())+".yml";
                var path = folder.resolve(file);
                if (install && !java.nio.file.Files.exists(path)) {
                    try (var one = Objects.requireNonNull(host.getResource(file))) {
                        core.data().files().write(path,one.readAllBytes());
                    }
                }
                if (java.nio.file.Files.exists(path)) editorFiles.add(file);
            }
            if (install) core.data().files().write(legacy,"quests: {}\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return editorFiles;
        } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException failure) {
            throw new IllegalStateException("Could not install quest definitions",failure);
        }
    }
    /** Sign block types (all wood kinds, wall and hanging signs); a field so tests need no server for block tags. */
    java.util.function.Predicate<Material> signs = type -> Tag.ALL_SIGNS.isTagged(type);
    /** Only a sign can be a board: the block type is checked first, so a click on any other block loads no block state. */
    public boolean isBoard(Location location) {
        if (location == null) return false;
        var block = location.getBlock();
        return signs.test(block.getType()) && block.getState() instanceof Sign sign &&
                sign.getPersistentDataContainer().has(boardKey,PersistentDataType.BYTE);
    }
    /** No quest board on this server: deliveries can be handed in from the journal. */
    public boolean boardless() { return boards.none(); }
    /** While no board is known, a loading chunk is searched for marked signs (boards from before boards.yml). */
    private void findBoards(Chunk chunk) {
        if (!boardSearch || !boards.none()) return;
        try {
            for (var state : chunk.getTileEntities(block -> signs.test(block.getType()),false))
                if (state instanceof Sign sign && sign.getPersistentDataContainer().has(boardKey,PersistentDataType.BYTE)) boards.add(state.getLocation());
        } catch (LinkageError notPaper) { boardSearch = false; }
    }
    public void refresh(Player p) { core.gui().hub().refresh(p,tab); refreshDock(p); }
    void refreshDock(Player p) { if (dock != null) dock.update(p); }
    /** Quests for the dock tile (tracked first); only called when the dock exists. */
    public List<QuestDock.Entry> dockEntries(Player p) {
        return QuestDock.entries(core.quests(),p.getUniqueId(),(quest,objective) -> journal.action(p,objective),quest -> journal.title(p,quest));
    }
    private void open(Player p, Location board) {
        journal.begin(p,board);
        core.gui().hub().open(p,tab);
    }
    private void saveCompleted() {
        save(completedFile,completed.changed());
        save(boardsFile,boards.changed());
    }
    private void save(java.nio.file.Path file,byte[] content) {
        if (content == null) return;
        try { core.data().files().write(file,content); }
        catch (java.io.IOException failure) { host.getLogger().log(java.util.logging.Level.SEVERE,"Could not save "+file.getFileName(),failure); }
    }
    private void registerRankings(boolean on) {
        try {
            if (CoreApi.has("placeholder-rankings"))
                completed.apply(host,core.placeholders(),on,lang.ref("ranking-completed"),lang.ref("ranking-completed-desc"));
        } catch (RuntimeException | LinkageError failure) { host.getLogger().warning("Ranking not offered: "+failure); }
    }
    private Set<String> workable(Collection<Quest> catalog) {
        var ids = new HashSet<String>();
        if (work != null) for (Quest quest : catalog) if (work.possible(quest)) ids.add(quest.id());
        return ids;
    }
    /** The built-in work quests; a quest of the same id in the server's catalog replaces one. */
    private List<Quest> workStarters() {
        try (var reader = new java.io.InputStreamReader(Objects.requireNonNull(host.getResource("work-quests.yml")),java.nio.charset.StandardCharsets.UTF_8)) {
            var yaml = new org.bukkit.configuration.file.YamlConfiguration();
            yaml.load(reader);
            return QuestCatalog.read(yaml);
        } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException failure) { throw new IllegalStateException(failure); }
    }
    private void reloadCatalog() {
        host.reloadConfig();
        var c = host.getConfig();
        enabled = enabled(c);
        var manager = core.quests();
        registerRankings(enabled && c.getBoolean(RANKINGS,true));
        workCatalog = List.of();
        workable = Set.of();
        if (!enabled) {
            manager.release(host);
            if (appliedRules != null && appliedRules.equals(manager.rules())) manager.configure(previousRules);
            appliedRules = null;
            trackedLine = false;
            return;
        }
        var next = new QuestRules(c.getInt("accept-limit"),c.getInt("daily-slots"),c.getInt("weekly-slots"),
                c.getBoolean("personal-rotation"),zone(c.getString("time-zone","UTC"),host.getLogger()::warning),
                resetTime(c.getString("reset-time","04:00"),host.getLogger()::warning),
                c.getBoolean("daily-reroll"),c.getBoolean("party-share"));
        List<Quest> entries;
        try { entries = QuestCatalog.load(host.getDataFolder().toPath(),message -> host.getLogger().warning("Quest catalog: "+message)); }
        catch (java.io.IOException failure) { throw new IllegalArgumentException("Could not read quest catalog",failure); }
        manager.release(host);
        if (work != null && c.getBoolean(WORK,true)) {
            manager.registerType(host,WorkQuests.DELIVER);
            manager.registerType(host,WorkQuests.HELP);
            var all = new ArrayList<>(entries);
            for (Quest starter : workStarters()) if (entries.stream().noneMatch(q -> q.id().equals(starter.id()))) all.add(starter);
            entries = all;
            workCatalog = entries.stream().filter(WorkQuests::uses).toList();
            workable = workable(workCatalog);
        }
        for (Quest q : entries) {
            // Without a matching work place on this server the quest could never be finished: it waits unseen.
            if (usesWork(q) && !workable.contains(q.id())) continue;
            try { manager.register(host,q); }
            catch (IllegalArgumentException failure) { host.getLogger().warning(q.id()+" — "+failure.getMessage()); }
        }
        manager.configure(next);
        appliedRules = next;
        trackedLine = c.getBoolean("tracked-line",true);
    }
    private static boolean usesWork(Quest quest) {
        return quest.stages().stream().flatMap(stage -> stage.objectives().stream()).anyMatch(o -> o.type().startsWith("vystormquests:work-"));
    }
    /** config.yml time-zone; an unknown zone falls back to UTC with a console warning naming the value. */
    static ZoneId zone(String value, java.util.function.Consumer<String> warning) {
        if (value == null || value.isBlank()) return ZoneId.of("UTC");
        try { return ZoneId.of(value.trim()); }
        catch (DateTimeException bad) {
            warning.accept("config.yml time-zone '"+value+"' is not a known time zone; using UTC.");
            return ZoneId.of("UTC");
        }
    }
    /** config.yml reset-time (HH:MM); an unreadable time falls back to 04:00 with a console warning naming the value. */
    static LocalTime resetTime(String value, java.util.function.Consumer<String> warning) {
        if (value == null || value.isBlank()) return LocalTime.of(4,0);
        try { return LocalTime.parse(value.trim()); }
        catch (DateTimeException bad) {
            warning.accept("config.yml reset-time '"+value+"' is not a time of day as HH:MM; using 04:00.");
            return LocalTime.of(4,0);
        }
    }
    /** The master switch; a config without the key (servers from 0.1.0) counts as on. */
    static boolean enabled(org.bukkit.configuration.ConfigurationSection config) { return config.getBoolean(SWITCH,true); }
    /** Saves and releases everything; called by {@link QuestsPlugin#onDisable()}. */
    void disable() {
        if (dock != null) dock.close();
        if (completedFile != null && core != null) saveCompleted();
        if (tasks != null) tasks.close();
        if (core != null) {
            var quests = core.quests();
            quests.release(host);
            if (appliedRules != null && appliedRules.equals(quests.rules())) quests.configure(previousRules);
        }
    }
    /**
     * {@code /quests [open|status|reload|admin]} through Core's command manager (help, tab completion, localized
     * descriptions under {@code commands.quests}). Without arguments a player opens the journal, the console gets the
     * status. {@code r} may be null in tests that only check the tree.
     */
    static CommandSpec commandSpec(QuestsRuntime r) {
        return CommandSpec.command("quests")
                .executes(ctx -> { if (ctx.isPlayer()) r.openCommand(ctx.sender()); else r.status(ctx.sender()); })
                .sub("open", s -> s.permission("vystormquests.play").executes(ctx -> r.openCommand(ctx.sender())))
                .sub("status", s -> s.executes(ctx -> r.status(ctx.sender())))
                .sub("reload", s -> s.permission("vystormquests.admin").executes(ctx -> r.reload(ctx.sender())))
                .sub("admin", s -> s.permission("vystormquests.admin").executes(ctx -> r.admin(ctx.sender())))
                .build();
    }
    void status(CommandSender sender) {
        if (!enabled) {
            lang.send(sender,"switched-off");
            var hint = core.settings().setupHint(sender,host);
            if (hint != null) core.compat().platform().sendMessage(sender,hint);
        } else lang.send(sender,"status","count",core.quests().definitions().size());
    }
    void reload(CommandSender sender) {
        try { reloadCatalog(); lang.send(sender,"reloaded"); }
        catch (RuntimeException failure) { lang.send(sender,"invalid","reason",failure.getMessage()); }
    }
    void admin(CommandSender sender) {
        if (sender instanceof Player p) core.settings().config().open(p,getName());
        else lang.send(sender,"console");
    }
    void openCommand(CommandSender sender) {
        if (sender instanceof Player p && p.hasPermission("vystormquests.play")) open(p,null);
        else lang.send(sender,"denied");
    }
}
