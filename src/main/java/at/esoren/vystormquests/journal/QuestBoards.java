package at.esoren.vystormquests.journal;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Where the server's quest boards are ({@code boards.yml}): a server without any board lets players turn in from the
 * journal, so the starter delivery cannot get stuck. Filled when a sign is marked, clicked or found in a loading
 * chunk; a board that is unmarked or broken leaves it. Any thread (Folia: sign and chunk events on region threads).
 * Internal, not API.
 */
public final class QuestBoards {
    private final Set<String> boards = new java.util.concurrent.ConcurrentSkipListSet<>();
    private volatile boolean dirty;
    /** A file that could not be read is kept as it is and never overwritten; the server then counts as having boards. */
    private volatile boolean broken;

    public void load(Path file,Consumer<String> errors) {
        if (!Files.exists(file)) return;
        var yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
            boards.addAll(yaml.getStringList("boards"));
        } catch (Exception failure) {
            broken = true;
            errors.accept(file.getFileName()+" could not be read; the journal hands in only at boards until it is repaired: "+failure.getMessage());
        }
    }
    /** No board known on this server: the journal may hand in deliveries itself. */
    public boolean none() { return !broken && boards.isEmpty(); }
    public void add(Location location) {
        String key = key(location);
        if (key != null && boards.add(key)) dirty = true;
    }
    public void remove(Location location) {
        String key = key(location);
        if (key != null && boards.remove(key)) dirty = true;
    }
    /** The file's new content, or null when nothing changed. */
    public synchronized byte[] changed() {
        if (!dirty || broken) return null;
        dirty = false;
        var yaml = new YamlConfiguration();
        yaml.set("boards",new ArrayList<>(boards));
        return yaml.saveToString().getBytes(StandardCharsets.UTF_8);
    }
    private static String key(Location location) {
        if (location == null || location.getWorld() == null) return null;
        return location.getWorld().getName()+","+location.getBlockX()+","+location.getBlockY()+","+location.getBlockZ();
    }
}
