package at.esoren.vystormquests.ranking;

import Vystorm.vystorm_core._advancedMethods.placeholderHandler.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** How many quests every player finished, offline players included: the ranking {@code vystormquests:completed}. Any thread (Folia: completions on player threads, saving and ranking reads elsewhere). Internal, not API. */
public final class CompletedQuests {
    static final String NAMESPACE = "vystormquests", KEY = "completed";
    private record Entry(String name,int count) {}
    private final Map<UUID,Entry> players = new LinkedHashMap<>();
    private boolean dirty;
    /** A file that could not be read is kept as it is and never overwritten. */
    private boolean broken;

    public synchronized void load(Path file,Consumer<String> errors) {
        if (!Files.exists(file)) return;
        var yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
            for (String id : yaml.getKeys(false))
                players.put(UUID.fromString(id),new Entry(yaml.getString(id+".name",""),yaml.getInt(id+".completed")));
        } catch (Exception failure) {
            broken = true;
            errors.accept(file.getFileName()+" could not be read; finished quests are not counted until it is repaired: "+failure.getMessage());
        }
    }
    public synchronized void add(UUID player,String name) {
        players.merge(player,new Entry(name,1),(old,one) -> new Entry(name,old.count()+1));
        dirty = true;
    }
    /** The file's new content, or null when nothing changed. */
    public synchronized byte[] changed() {
        if (!dirty || broken) return null;
        dirty = false;
        var yaml = new YamlConfiguration();
        players.forEach((id,entry) -> { yaml.set(id+".name",entry.name()); yaml.set(id+".completed",entry.count()); });
        return yaml.saveToString().getBytes(StandardCharsets.UTF_8);
    }
    synchronized List<RankingSource.Row> top(int n) {
        return players.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<UUID,Entry> e) -> e.getValue().count()).reversed().thenComparing(e -> e.getValue().name()))
                .limit(Math.max(0,n)).map(e -> new RankingSource.Row(e.getKey(),e.getValue().name(),e.getValue().count())).toList();
    }
    public void apply(Plugin plugin,PlaceholderInterface registry,boolean on,String label,String description) {
        if (on) registry.register(plugin,NAMESPACE).ranking(KEY,RankingInfo.of(label,description),this::top);
        else registry.namespace(NAMESPACE).ifPresent(ns -> ns.removeRanking(KEY));
    }
}
