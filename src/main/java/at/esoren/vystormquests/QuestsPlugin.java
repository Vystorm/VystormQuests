package at.esoren.vystormquests;

import Vystorm.vystorm_core.API;
import Vystorm.vystorm_core.CoreApi;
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

public final class QuestsPlugin extends JavaPlugin {
    API core;
    Lang lang;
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
    static final String SWITCH = "quests.enabled";

    @Override public void onEnable() {
        if (!CoreApi.atLeast("0.88.0") || !CoreApi.has("quest-stages")) {
            getLogger().severe("VystormQuests requires Vystorm Core with staged quest support (0.88.0 or newer).");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core = CoreApi.api().orElseThrow();
        saveDefaultConfig();
        var starterFiles = installStarters();
        previousRules = core.quests().rules();
        reloadCatalog();
        lang = core.lang().register(this);
        tasks = core.tasks().of(this,"journal");
        journal = new Journal(this);
        tab = core.gui().hub().tab(this, HubTab.localized("journal",p -> lang.component(p,"journal"),50,
                p -> p.hasPermission("vystormquests.play"), journal::render));
        try {
            if (CoreApi.has(QuestDock.CAPABILITY)) dock = new QuestDock(this);
        } catch (RuntimeException | LinkageError older) { dock = null; }
        var settings = core.settings().config();
        settings.register(this,"config.yml",this::reloadCatalog);
        settings.register(this,"quests.yml",this::reloadCatalog,false);
        for (String file : starterFiles) settings.register(this,file,this::reloadCatalog,false);
        settings.feature(this,SWITCH,lang.ref("quests-enabled"),lang.ref("quests-enabled-desc"));
        for (String key : List.of("personal-rotation","daily-reroll","party-share","tracked-line"))
            settings.feature(this,key,lang.ref(key),lang.ref(key+"-desc"));
        boardKey = new NamespacedKey(this,"board");
        var stages = core.priority().stages();
        stages.handle(this,SignChangeEvent.class,OBSERVE,e -> {
            if (e.getSide() != org.bukkit.block.sign.Side.FRONT) return;
            boolean marked = "[quests]".equalsIgnoreCase(e.getLine(0)) && e.getPlayer().hasPermission("vystormquests.admin");
            var block = e.getBlock();
            if (!marked && !isBoard(block.getLocation())) return;
            tasks.regionLater(block.getLocation(), 1, () -> {
                if (!(block.getState() instanceof Sign sign)) return;
                if (marked && "[quests]".equalsIgnoreCase(sign.getLine(0))) sign.getPersistentDataContainer().set(boardKey,PersistentDataType.BYTE,(byte)1);
                else sign.getPersistentDataContainer().remove(boardKey);
                sign.update();
            });
        });
        stages.handle(this,PlayerInteractEvent.class,ACT,e -> {
            if (!enabled || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null ||
                    !e.getPlayer().hasPermission("vystormquests.play") || !isBoard(e.getClickedBlock().getLocation())) return;
            e.setCancelled(true);
            open(e.getPlayer(),e.getClickedBlock().getLocation());
        });
        stages.handle(this,PlayerQuitEvent.class,OBSERVE,e -> { journal.forget(e.getPlayer()); parked.remove(e.getPlayer().getUniqueId()); });
        stages.handle(this,QuestChangeEvent.class,OBSERVE,e -> {
            if (e.state().status() == QuestState.Status.COMPLETED) {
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
        var folder = getDataFolder().toPath();
        var legacy = folder.resolve("quests.yml");
        boolean install = !java.nio.file.Files.exists(legacy);
        var editorFiles = new ArrayList<String>();
        try (var stream = Objects.requireNonNull(getResource("quests.yml"));
             var reader = new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)) {
            var yaml = new org.bukkit.configuration.file.YamlConfiguration();
            yaml.load(reader);
            for (var quest : QuestCatalog.read(yaml)) {
                String file = "quests/"+quest.id().substring("quests:".length())+".yml";
                var path = folder.resolve(file);
                if (install && !java.nio.file.Files.exists(path)) {
                    try (var one = Objects.requireNonNull(getResource(file))) {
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
    boolean isBoard(Location location) {
        return location != null && location.getBlock().getState() instanceof Sign sign &&
                sign.getPersistentDataContainer().has(boardKey,PersistentDataType.BYTE);
    }
    void refresh(Player p) { core.gui().hub().refresh(p,tab); refreshDock(p); }
    void refreshDock(Player p) { if (dock != null) dock.update(p); }
    /** Quests for the dock tile (tracked first); only called when the dock exists. */
    List<QuestDock.Entry> dockEntries(Player p) {
        return QuestDock.entries(core.quests(),p.getUniqueId(),(quest,objective) -> journal.action(p,objective),quest -> journal.title(p,quest));
    }
    private void open(Player p, Location board) {
        journal.begin(p,board);
        core.gui().hub().open(p,tab);
    }
    private void reloadCatalog() {
        reloadConfig();
        var c = getConfig();
        enabled = enabled(c);
        var manager = core.quests();
        if (!enabled) {
            manager.release(this);
            if (appliedRules != null && appliedRules.equals(manager.rules())) manager.configure(previousRules);
            appliedRules = null;
            trackedLine = false;
            return;
        }
        var next = new QuestRules(c.getInt("accept-limit"),c.getInt("daily-slots"),c.getInt("weekly-slots"),
                c.getBoolean("personal-rotation"),ZoneId.of(c.getString("time-zone","UTC")),LocalTime.parse(c.getString("reset-time","04:00")),
                c.getBoolean("daily-reroll"),c.getBoolean("party-share"));
        List<Quest> entries;
        try { entries = QuestCatalog.load(getDataFolder().toPath(),message -> getLogger().warning("Quest catalog: "+message)); }
        catch (java.io.IOException failure) { throw new IllegalArgumentException("Could not read quest catalog",failure); }
        manager.release(this);
        for (Quest q : entries) {
            try { manager.register(this,q); }
            catch (IllegalArgumentException failure) { getLogger().warning(q.id()+" — "+failure.getMessage()); }
        }
        manager.configure(next);
        appliedRules = next;
        trackedLine = c.getBoolean("tracked-line",true);
    }
    /** The master switch; a config without the key (servers from 0.1.0) counts as on. */
    static boolean enabled(org.bukkit.configuration.ConfigurationSection config) { return config.getBoolean(SWITCH,true); }
    @Override public void onDisable() {
        if (dock != null) dock.close();
        if (tasks != null) tasks.close();
        if (core != null) {
            var quests = core.quests();
            quests.release(this);
            if (appliedRules != null && appliedRules.equals(quests.rules())) quests.configure(previousRules);
        }
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? (sender instanceof Player ? "open" : "status") : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "status" -> {
                if (!enabled) {
                    lang.send(sender,"switched-off");
                    var hint = core.settings().setupHint(sender,this);
                    if (hint != null) core.compat().platform().sendMessage(sender,hint);
                } else lang.send(sender,"status","count",core.quests().definitions().size());
            }
            case "reload", "admin" -> {
                if (!sender.hasPermission("vystormquests.admin")) lang.send(sender,"denied");
                else if (action.equals("reload")) {
                    try { reloadCatalog(); lang.send(sender,"reloaded"); }
                    catch (RuntimeException failure) { lang.send(sender,"invalid","reason",failure.getMessage()); }
                } else if (sender instanceof Player p) core.settings().config().open(p,getName());
                else lang.send(sender,"console");
            }
            case "open" -> {
                if (sender instanceof Player p && p.hasPermission("vystormquests.play")) open(p,null);
                else lang.send(sender,"denied");
            }
            default -> { return false; }
        }
        return true;
    }
}
