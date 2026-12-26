package at.esoren.vystormquests.catalog;

import Vystorm.vystorm_core.quest.Quest;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Reads quest definitions from quests.yml and the quests/ folder into Core quests. Any thread (no server state). Internal, not API. */
public final class QuestCatalog {
    private static ConfigurationSection section(ConfigurationSection parent,String key) {
        var section = parent.getConfigurationSection(key);
        if (section == null) throw new IllegalArgumentException("Expected a section at " + parent.getCurrentPath() + "." + key);
        return section;
    }
    private static List<Quest.Objective> objectives(ConfigurationSection row) {
        var root = section(row,"objectives");
        var result = new ArrayList<Quest.Objective>();
        for (String id : root.getKeys(false)) {
            var step = section(root,id);
            result.add(new Quest.Objective(step.getString("type",""),step.getString("target","*"),step.getInt("amount")));
        }
        return result;
    }
    private static Quest.Reward reward(ConfigurationSection row) {
        if (!row.contains("reward")) return Quest.Reward.EMPTY;
        var rewards = section(row,"reward");
        var items = new EnumMap<Material,Integer>(Material.class);
        if (rewards.contains("items")) {
            var contents = section(rewards,"items");
            for (String item : contents.getKeys(false))
                items.put(Material.valueOf(item.toUpperCase(Locale.ROOT)),contents.getInt(item));
        }
        return new Quest.Reward(rewards.getInt("experience"),rewards.getDouble("money"),items,rewards.getStringList("commands"));
    }
    private static String qualified(String id) { return id.isEmpty() || id.contains(":") ? id : "quests:"+id; }
    private static void integer(ConfigurationSection row,String key) {
        if (row.contains(key) && !row.isInt(key) && !row.isLong(key))
            throw new IllegalArgumentException(row.getCurrentPath()+"."+key+" must be an integer");
    }
    /**
     * The from/until window of a stage. A time that cannot be read skips the whole window (the stage is open all day)
     * with a warning naming the bad value, instead of rejecting the quest.
     */
    private static LocalTime[] window(ConfigurationSection c,Consumer<String> warnings) {
        try {
            return new LocalTime[] {c.contains("from") ? LocalTime.parse(c.getString("from","").trim()) : null,
                    c.contains("until") ? LocalTime.parse(c.getString("until","").trim()) : null};
        } catch (java.time.DateTimeException bad) {
            warnings.accept(c.getCurrentPath()+" — from '"+c.getString("from","")+"' / until '"+c.getString("until","")
                    +"' is not a time of day as HH:MM; this time window is ignored");
            return new LocalTime[2];
        }
    }
    private static Quest.Stage stage(String id,ConfigurationSection row,String following,Consumer<String> warnings) {
        integer(row,"seconds");
        if (row.contains("choices") && (!(row.get("choices") instanceof List<?> list) || list.isEmpty() || !list.stream().allMatch(String.class::isInstance)))
            throw new IllegalArgumentException("Expected a list of stage IDs at "+row.getCurrentPath()+".choices");
        var steps = objectives(row);
        int required = switch (row.getString("require","all")) {
            case "all" -> steps.size();
            case "any" -> 1;
            default -> Integer.parseInt(row.getString("require"));
        };
        var conditions = Quest.Conditions.NONE;
        if (row.contains("conditions")) {
            var c = section(row,"conditions");
            integer(c,"level");
            var window = window(c,warnings);
            conditions = new Quest.Conditions(c.getString("permission",""),c.getInt("level"),window[0],window[1],
                    c.getString("region",""),qualified(c.getString("previous-quest","")));
        }
        var outcomes = new LinkedHashMap<Integer,String>();
        if (row.contains("outcomes")) {
            var keys = List.copyOf(section(row,"objectives").getKeys(false));
            var edges = section(row,"outcomes");
            for (String key : edges.getKeys(false)) outcomes.put(keys.indexOf(key),edges.getString(key));
        }
        var choices = row.getStringList("choices");
        boolean reset = switch (row.getString("on-timeout","fail")) {
            case "reset" -> true;
            case "fail" -> false;
            default -> throw new IllegalArgumentException("Unknown on-timeout in "+id);
        };
        return new Quest.Stage(id,row.getString("text",id),row.getString("marker",""),row.getBoolean("hidden"),
                steps,required,conditions,row.getLong("seconds"),reset,
                row.getString("next",choices.isEmpty() ? following : ""),choices,outcomes,reward(row));
    }
    private static Quest parse(String id,ConfigurationSection row,Consumer<String> warnings) {
        String title = row.getString("title","");
        Quest.Kind kind = Quest.Kind.valueOf(row.getString("kind","once").toUpperCase(Locale.ROOT));
        String pre = qualified(row.getString("prerequisite",""));
        long cooldown = row.getLong("cooldown-seconds");
        integer(row,"version");
        int version = row.getInt("version",1);
        List<Quest.Stage> stages = new ArrayList<>();
        if (row.contains("stages")) {
            var root = section(row,"stages");
            var ids = List.copyOf(root.getKeys(false));
            for (int i = 0; i < ids.size(); i++)
                stages.add(stage(ids.get(i),section(root,ids.get(i)),i+1 < ids.size() ? ids.get(i+1) : "",warnings));
        } else {
            var flat = new Quest("quests:"+id,title,objectives(row),kind,pre,cooldown,reward(row));
            stages.addAll(flat.stages());
        }
        if (stages.isEmpty()) throw new IllegalArgumentException("Empty stage graph");
        return new Quest("quests:"+id,title,stages.getFirst().objectives(),kind,pre,cooldown,reward(row),version,stages);
    }
    private static void add(Map<String,Quest> all,String id,ConfigurationSection row,Consumer<String> warnings) {
        var quest = parse(id,row,warnings);
        if (all.putIfAbsent(quest.id(),quest) != null) throw new IllegalArgumentException("Duplicate "+quest.id());
    }
    private static void rows(ConfigurationSection yaml,Map<String,Quest> all,Consumer<String> errors) {
        var root = section(yaml,"quests");
        for (String id : root.getKeys(false)) {
            try { add(all,id,section(root,id),warning -> errors.accept(id+" — "+warning)); }
            catch (RuntimeException failure) { errors.accept(id+" — "+failure.getMessage()); }
        }
    }
    private static List<Quest> validate(Map<String,Quest> all,Consumer<String> errors) {
        var valid = new ArrayList<Quest>();
        for (Quest q : all.values()) {
            var seen = new HashSet<String>();
            String next = q.id();
            while (next.startsWith("quests:") && seen.add(next) && all.containsKey(next))
                next = all.get(next).prerequisite();
            if (next.startsWith("quests:")) errors.accept(q.id()+" — invalid prerequisite "+next);
            else valid.add(q);
        }
        return List.copyOf(valid);
    }
    public static List<Quest> read(ConfigurationSection yaml) {
        Consumer<String> strict = message -> { throw new IllegalArgumentException(message); };
        var all = new LinkedHashMap<String,Quest>();
        rows(yaml,all,strict);
        return validate(all,strict);
    }
    /** Recover independent child mappings of an older block-style catalog after a parser error. */
    private static void recoverLegacy(List<String> lines,Map<String,Quest> all,Consumer<String> errors) {
        boolean inside = false;
        int indentation = -1;
        var block = new ArrayList<String>();
        for (String line : lines) {
            String content = line.stripLeading();
            if (content.isBlank() || content.startsWith("#")) {
                if (!block.isEmpty()) block.add(line);
                continue;
            }
            int depth = line.length()-content.length();
            if (depth == 0) {
                if (!block.isEmpty()) recoverBlock(block,all,errors);
                block.clear();
                indentation = -1;
                inside = content.matches("quests:[ \\t]*(#.*)?");
            } else if (inside) {
                if (indentation < 0) indentation = depth;
                if (depth == indentation && !block.isEmpty()) {
                    recoverBlock(block,all,errors);
                    block.clear();
                }
                block.add(line);
            }
        }
        if (!block.isEmpty()) recoverBlock(block,all,errors);
    }
    private static void recoverBlock(List<String> block,Map<String,Quest> all,Consumer<String> errors) {
        var one = new YamlConfiguration();
        try { one.loadFromString("quests:\n"+String.join("\n",block)); rows(one,all,errors); }
        catch (Exception failure) { errors.accept(block.getFirst().strip()+" — "+failure.getMessage()); }
    }
    public static List<Quest> load(Path folder,Consumer<String> errors) throws IOException {
        var all = new LinkedHashMap<String,Quest>();
        var aggregate = folder.resolve("quests.yml");
        if (Files.exists(aggregate)) {
            var yaml = new YamlConfiguration();
            try { yaml.load(aggregate.toFile()); rows(yaml,all,errors); }
            catch (org.bukkit.configuration.InvalidConfigurationException failure) {
                // Older catalogs store independent quest mappings in one document. Recover intact siblings.
                errors.accept("quests.yml — "+failure.getMessage());
                recoverLegacy(Files.readAllLines(aggregate),all,errors);
            } catch (IllegalArgumentException ex) { errors.accept("quests.yml — "+ex.getMessage()); }
        }
        var files = folder.resolve("quests");
        if (Files.isDirectory(files)) try (var paths = Files.list(files)) {
            for (var path : paths.filter(p -> p.toString().endsWith(".yml")).sorted().toList()) {
                var yaml = new YamlConfiguration();
                String file = path.getFileName().toString();
                try { yaml.load(path.toFile()); add(all,file.substring(0,file.length()-4),yaml,warning -> errors.accept(file+" — "+warning)); }
                catch (Exception failure) { errors.accept(file+" — "+failure.getMessage()); }
            }
        }
        return validate(all,errors);
    }
}
