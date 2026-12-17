package at.esoren.vystormquests.work;

import at.esoren.vystormquests.catalog.QuestCatalog;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import Vystorm.vystorm_core.offer.*;
import Vystorm.vystorm_core.quest.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class WorkQuestsTest {
    private final World world = mock(World.class);
    private final OffersInterface offers = OfferTesting.detached();
    private final QuestInterface quests = mock(QuestInterface.class);
    private final Plugin forge = mock(Plugin.class);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final List<String> calls = new ArrayList<>();
    private boolean built = true;

    private WorkQuests work() {
        when(forge.isEnabled()).thenReturn(true);
        when(forge.getName()).thenReturn("Forge");
        when(player.getUniqueId()).thenReturn(id);
        offers.offer(forge,WorkPlaces.CONTRACT,new WorkPlaces() {
            @Override public List<WorkPlace> all() {
                return List.of(new WorkPlace("snap:t1/p3","t1","mill","miller",new Location(world,0,64,0),new Location(world,1.5,64,0.5),
                        new Location(world,5,64,5),null,List.of("minecraft:wheat"),List.of(),"","WORKING",built));
            }
            @Override public int deliver(String target,String item,int amount) { calls.add("deliver "+target+" "+item+" "+amount); return Math.min(amount,10); }
            @Override public boolean workAt(String target,UUID worker,int seconds) { calls.add("work "+target+" "+seconds); return true; }
        });
        return new WorkQuests(offers,quests);
    }
    private Quest accepted(String type,String target,int amount,int done) {
        var quest = new Quest("test:q","Q",List.of(new Quest.Objective(type,target,amount)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
        when(quests.definitions()).thenReturn(List.of(quest));
        when(quests.state(id,quest.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(done),0));
        return quest;
    }
    private ItemStack holding(Material type,int amount) {
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        var inventory = mock(PlayerInventory.class);
        when(inventory.getItemInMainHand()).thenReturn(stack);
        when(player.getInventory()).thenReturn(inventory);
        return stack;
    }
    private Block block(int x,int y,int z) {
        var block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(x); when(block.getY()).thenReturn(y); when(block.getZ()).thenReturn(z);
        return block;
    }

    @Test void deliveryTakesOnlyWhatTheQuestNeedsAndTheStoreHolds() {
        var work = work();
        accepted(WorkQuests.DELIVER,"mill/WHEAT",16,4);
        var stack = holding(Material.WHEAT,64);
        assertTrue(work.deliver(player,block(5,64,5)));
        assertEquals(List.of("deliver snap:t1/p3 minecraft:wheat 12"),calls);
        verify(stack).setAmount(54);
        verify(quests).advance(eq(player),eq(WorkQuests.DELIVER),contains("mill/WHEAT"),eq(10));
    }
    @Test void otherChestsOtherItemsAndPlayersWithoutTheQuestStayAlone() {
        var work = work();
        accepted(WorkQuests.DELIVER,"mill/WHEAT",16,0);
        holding(Material.WHEAT,64);
        assertFalse(work.deliver(player,block(6,64,5)));
        holding(Material.STONE,64);
        assertFalse(work.deliver(player,block(5,64,5)));
        holding(Material.WHEAT,64);
        accepted(WorkQuests.DELIVER,"mill/WHEAT",16,16);
        assertFalse(work.deliver(player,block(5,64,5)));
        assertEquals(List.of(),calls);
    }
    @Test void helpCountsOnlyAtTheStation() {
        var work = work();
        accepted(WorkQuests.HELP,"miller",60,0);
        when(player.getLocation()).thenReturn(new Location(world,30,64,0));
        work.help(List.of(player));
        assertEquals(List.of(),calls);
        when(player.getLocation()).thenReturn(new Location(world,2,64,0));
        work.help(List.of(player));
        assertEquals(List.of("work snap:t1/p3 5"),calls);
        verify(quests).advance(eq(player),eq(WorkQuests.HELP),contains("miller"),eq(5));
    }
    @Test void questsWaitUntilTheirPlaceIsBuiltAndEndWithItsPlugin() {
        var work = work();
        var quest = accepted(WorkQuests.DELIVER,"mill/WHEAT",16,0);
        assertTrue(work.possible(quest));
        assertFalse(work.possible(accepted(WorkQuests.DELIVER,"bakery",1,0)));
        built = false;
        assertFalse(work.possible(quest));
        built = true;
        when(forge.isEnabled()).thenReturn(false);
        assertFalse(work.possible(quest));
    }
    @Test void builtInWorkQuestsAreValidAndUseWorkTypes() throws Exception {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        yaml.load(new java.io.InputStreamReader(WorkQuestsTest.class.getResourceAsStream("/work-quests.yml"),java.nio.charset.StandardCharsets.UTF_8));
        var read = QuestCatalog.read(yaml);
        assertEquals(4,read.size());
        assertTrue(read.stream().allMatch(WorkQuests::uses));
        var en = new org.bukkit.configuration.file.YamlConfiguration();
        en.load(new java.io.InputStreamReader(WorkQuestsTest.class.getResourceAsStream("/lang/en.yml"),java.nio.charset.StandardCharsets.UTF_8));
        for (var quest : read) assertTrue(en.isString(quest.title().substring(1)),quest.title());
    }
}
