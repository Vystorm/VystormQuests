package at.esoren.vystormquests.work;

import Vystorm.vystorm_core.offer.OffersInterface;
import Vystorm.vystorm_core.offer.WorkPlaces;
import Vystorm.vystorm_core.quest.*;
import static Vystorm.vystorm_core.quest.QuestState.Status.ACCEPTED;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Quests at work places other plugins offer through Core (the mill, bakery or mine of a WorldForge snap town):
 * "bring 16 wheat to the mill" and "help at the mill for a minute". Targets: the place itself ({@code snap:t1/p3}),
 * its building type ({@code mill}), its job ({@code miller}) or {@code *}; a delivery may add the item after a slash
 * ({@code mill/WHEAT}).
 *
 * <p>The only class that names Core's offer types: used only with the capability {@code work-places} (Core 0.88.2).
 * Server thread. Internal, not API.
 */
public final class WorkQuests {
    public static final String DELIVER = "vystormquests:work-deliver", HELP = "vystormquests:work-help";
    /** Seconds between two looks at the players; each counts as that much help. */
    public static final int HELP_SECONDS = 5;
    private static final double NEAR = 3;

    private final OffersInterface offers;
    private final QuestInterface quests;
    public WorkQuests(OffersInterface offers,QuestInterface quests) { this.offers = offers; this.quests = quests; }

    public static boolean uses(Quest quest) {
        return quest.stages().stream().flatMap(stage -> stage.objectives().stream()).anyMatch(WorkQuests::work);
    }
    static boolean work(Quest.Objective objective) { return objective.type().equals(DELIVER) || objective.type().equals(HELP); }

    /** Finished work places only: a building site takes nothing. */
    private List<WorkPlaces.WorkPlace> places() {
        return WorkPlaces.allOf(offers.all(WorkPlaces.CONTRACT)).stream().filter(WorkPlaces.WorkPlace::built).toList();
    }
    /** Whether every work objective of the quest has a place on this server. */
    public boolean possible(Quest quest) {
        var places = places();
        return quest.stages().stream().flatMap(stage -> stage.objectives().stream()).filter(WorkQuests::work)
                .allMatch(objective -> places.stream().anyMatch(place -> objective.type().equals(HELP)
                        ? matches(objective.target(),place,null)
                        : place.accepts().stream().anyMatch(item -> matches(objective.target(),place,item))));
    }
    /** The names a place answers to, joined as the quest engine expects alternatives. */
    static String targets(WorkPlaces.WorkPlace place,String item) {
        var names = new LinkedHashSet<String>();
        for (String name : List.of(place.target(),place.type(),place.job())) if (!name.isBlank()) {
            names.add(name);
            if (item != null) names.add(name+"/"+plain(item));
        }
        if (item != null) names.add("*/"+plain(item));
        return String.join("|",names);
    }
    static boolean matches(String target,WorkPlaces.WorkPlace place,String item) {
        return target.equals("*") || Arrays.stream(targets(place,item).split("\\|")).anyMatch(target::equalsIgnoreCase);
    }
    private static String plain(String item) {
        String id = item.startsWith("minecraft:") ? item.substring("minecraft:".length()) : item;
        return id.toUpperCase(Locale.ROOT);
    }

    /** The most any accepted quest still needs of this work; 0 = no quest asks for it. */
    private int needed(Player player,String type,WorkPlaces.WorkPlace place,String item) {
        int most = 0;
        for (Quest quest : quests.definitions()) {
            if (!uses(quest)) continue;
            var state = quests.state(player.getUniqueId(),quest.id());
            var stage = state.status() == ACCEPTED ? quest.stage(state.stageId()) : null;
            if (stage == null) continue;
            for (int i = 0; i < stage.objectives().size(); i++) {
                var objective = stage.objectives().get(i);
                int done = i < state.progress().size() ? state.progress().get(i) : 0;
                if (objective.type().equals(type) && matches(objective.target(),place,item)) most = Math.max(most,objective.amount()-done);
            }
        }
        return most;
    }

    /**
     * Right-click on a block with an item in hand: at the input store of a work place it goes in, as many as an
     * accepted quest needs.
     *
     * @return whether the click was a delivery (then nothing else may happen)
     */
    public boolean deliver(Player player,Block clicked) {
        var hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getAmount() < 1 || hand.getType() == org.bukkit.Material.AIR) return false;
        // A named item is not plain wheat (snap goods such as flour are named sugar).
        if (hand.hasItemMeta() && hand.getItemMeta().hasDisplayName()) return false;
        String item = hand.getType().getKey().toString();
        for (var place : places()) {
            if (!at(place.input(),clicked) || !place.accepts().contains(item)) continue;
            int wanted = Math.min(hand.getAmount(),needed(player,DELIVER,place,item));
            if (wanted < 1) continue;
            var provider = WorkPlaces.ownerOf(offers.all(WorkPlaces.CONTRACT),place.target()).orElse(null);
            int taken = provider == null ? 0 : Math.min(wanted,provider.deliver(place.target(),item,wanted));
            if (taken < 1) continue;
            hand.setAmount(hand.getAmount()-taken);
            quests.advance(player,DELIVER,targets(place,item),taken);
            return true;
        }
        return false;
    }
    private static boolean at(Location store,Block block) {
        return store != null && store.getWorld() != null && store.getWorld().equals(block.getWorld()) && store.getBlockX() == block.getX()
                && store.getBlockY() == block.getY() && store.getBlockZ() == block.getZ();
    }

    /** Every {@link #HELP_SECONDS}: players who stand at a station their quest names are working there. */
    public void help(Collection<? extends Player> players) {
        if (quests.definitions().stream().noneMatch(WorkQuests::uses)) return;
        var places = places();
        if (places.isEmpty()) return;
        for (Player player : players) {
            if (player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            for (var place : places) {
                if (!place.near(player.getLocation(),NEAR) || needed(player,HELP,place,null) < 1) continue;
                var provider = WorkPlaces.ownerOf(offers.all(WorkPlaces.CONTRACT),place.target()).orElse(null);
                if (provider == null || !provider.workAt(place.target(),player.getUniqueId(),HELP_SECONDS)) continue;
                quests.advance(player,HELP,targets(place,null),HELP_SECONDS);
                break;
            }
        }
    }
}
