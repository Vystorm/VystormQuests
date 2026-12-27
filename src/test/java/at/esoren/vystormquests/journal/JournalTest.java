package at.esoren.vystormquests.journal;

import at.esoren.vystormquests.QuestsRuntime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import Vystorm.vystorm_core.API;
import Vystorm.vystorm_core.hub.HubCanvas;
import Vystorm.vystorm_core.lang.Lang;
import Vystorm.vystorm_core.quest.*;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class JournalTest {
    @Test void deliveryChecksTheBoardAgainAtClickTime() {
        var plugin = mock(QuestsRuntime.class);
        plugin.core = mock(API.class);
        plugin.lang = mock(Lang.class);
        var manager = mock(QuestInterface.class);
        when(plugin.core.quests()).thenReturn(manager);
        when(manager.rules()).thenReturn(QuestRules.DEFAULT);
        var quest = new Quest("test:wheat","Wheat",List.of(new Quest.Objective("deliver","WHEAT",3)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
        when(manager.definitions()).thenReturn(List.of(quest));
        var player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(manager.state(id,quest.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(0),0));
        when(manager.tracked(id)).thenReturn(quest.id());
        var world = mock(org.bukkit.World.class);
        var board = new org.bukkit.Location(world,1,65,2);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(board.clone());
        when(plugin.isBoard(board)).thenReturn(true);
        var canvas = mock(HubCanvas.class);
        when(canvas.width()).thenReturn(7);
        when(canvas.height()).thenReturn(5);
        var journal = new Journal(plugin);
        journal.begin(player,board);
        journal.render(canvas,player);
        var select = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(canvas).button(eq(0),eq(0),any(),select.capture());
        select.getValue().run();
        journal.render(canvas,player);
        var turnIn = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(canvas).button(eq(4),eq(1),nullable(Component.class),turnIn.capture());
        when(player.getLocation()).thenReturn(board.clone().add(20,0,0));
        turnIn.getValue().run();
        verify(manager,never()).turnIn(any(),anyString(),anyInt());
        when(player.getLocation()).thenReturn(board.clone());
        turnIn.getValue().run();
        verify(manager).turnIn(player,quest.id(),0);
    }
    @Test void withoutAnyBoardOnTheServerTheJournalHandsInDeliveries() {
        var plugin = mock(QuestsRuntime.class);
        plugin.core = mock(API.class);
        plugin.lang = mock(Lang.class);
        var manager = mock(QuestInterface.class);
        when(plugin.core.quests()).thenReturn(manager);
        when(manager.rules()).thenReturn(QuestRules.DEFAULT);
        var quest = new Quest("test:wheat","Wheat",List.of(new Quest.Objective("deliver","WHEAT",3)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
        when(manager.definitions()).thenReturn(List.of(quest));
        var player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(manager.state(id,quest.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(0),0));
        when(manager.tracked(id)).thenReturn(quest.id());
        var canvas = mock(HubCanvas.class);
        when(canvas.width()).thenReturn(7);
        when(canvas.height()).thenReturn(5);
        var journal = new Journal(plugin);
        journal.begin(player,null);
        journal.render(canvas,player);
        var select = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(canvas).button(eq(0),eq(0),any(),select.capture());
        select.getValue().run();
        when(plugin.boardless()).thenReturn(false);
        journal.render(canvas,player);
        verify(canvas,never()).button(eq(4),eq(1),nullable(Component.class),any());
        when(plugin.boardless()).thenReturn(true);
        journal.render(canvas,player);
        var turnIn = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(canvas).button(eq(4),eq(1),nullable(Component.class),turnIn.capture());
        when(plugin.boardless()).thenReturn(false);
        turnIn.getValue().run();
        verify(manager,never()).turnIn(any(),anyString(),anyInt());
        when(plugin.boardless()).thenReturn(true);
        turnIn.getValue().run();
        verify(manager).turnIn(player,quest.id(),0);
    }
    @Test void listRowShowsKindAndStatusInOneCell() {
        var plugin = mock(QuestsRuntime.class);
        plugin.core = mock(API.class);
        plugin.lang = mock(Lang.class,call -> call.getMethod().getName().equals("component")
                ? Component.text((String) call.getArgument(1)) : RETURNS_DEFAULTS.answer(call));
        var manager = mock(QuestInterface.class);
        when(plugin.core.quests()).thenReturn(manager);
        when(manager.rules()).thenReturn(QuestRules.DEFAULT);
        var q = new Quest("test:stone","Stone",List.of(new Quest.Objective("break","STONE",1)),Quest.Kind.REPEATABLE,"",0,Quest.Reward.EMPTY);
        when(manager.definitions()).thenReturn(List.of(q));
        var player = mock(Player.class);
        var uuid = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(uuid);
        when(manager.state(uuid,q.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(0),0));
        var canvas = mock(HubCanvas.class);
        when(canvas.width()).thenReturn(11);
        when(canvas.height()).thenReturn(7);
        new Journal(plugin).render(canvas,player);
        var cell = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(canvas).label(eq(2),eq(0),cell.capture());
        assertEquals("repeatable · accepted",net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(cell.getValue()));
        verify(canvas,never()).label(eq(4),eq(0),any());
    }
    @Test void chestSizedJournalAcceptsTracksAndRequiresSecondClickToAbandon() {
        var plugin = mock(QuestsRuntime.class);
        plugin.core = mock(API.class);
        plugin.lang = mock(Lang.class);
        var manager = mock(QuestInterface.class);
        when(plugin.core.quests()).thenReturn(manager);
        when(manager.rules()).thenReturn(QuestRules.DEFAULT);
        var q = new Quest("test:stone","Stone",List.of(new Quest.Objective("break","STONE",1)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
        when(manager.definitions()).thenReturn(List.of(q));
        var player = mock(Player.class);
        var uuid = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(uuid);
        when(manager.state(uuid,q.id())).thenReturn(new QuestState(QuestState.Status.OFFERED,List.of(0),0));
        when(manager.tracked(uuid)).thenReturn("");
        when(manager.accept(player,q.id())).thenReturn(true);

        var canvas = mock(HubCanvas.class);
        when(canvas.width()).thenReturn(7);
        when(canvas.height()).thenReturn(5);
        Map<String,Runnable> buttons = new HashMap<>();
        doAnswer(call -> {
            int x = call.getArgument(0), y = call.getArgument(1);
            assertTrue(x >= 0 && x < 7 && y >= 0 && y < 5);
            buttons.put(x + "," + y, call.getArgument(3));
            return null;
        }).when(canvas).button(anyInt(),anyInt(),nullable(Component.class),any());
        var journal = new Journal(plugin);
        journal.begin(player,null);
        journal.render(canvas,player);
        buttons.get("0,0").run();
        journal.render(canvas,player);
        buttons.get("2,4").run();
        verify(manager).accept(player,q.id());

        when(manager.state(uuid,q.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(0),0));
        journal.render(canvas,player);
        buttons.get("2,4").run();
        verify(manager).track(player,q.id());
        buttons.get("4,4").run();
        verify(manager,never()).abandon(any(),anyString());
        journal.render(canvas,player);
        buttons.get("4,4").run();
        verify(manager).abandon(player,q.id());
    }

    @Test void journalRevealsHiddenStageAfterAcceptAndRoutesChoiceThroughManager() {
        var plugin = mock(QuestsRuntime.class);
        plugin.core = mock(API.class);
        plugin.lang = mock(Lang.class);
        var manager = mock(QuestInterface.class);
        when(plugin.core.quests()).thenReturn(manager);
        when(manager.rules()).thenReturn(QuestRules.DEFAULT);
        var objectives = List.of(new Quest.Objective("custom","secret-target",1));
        var start = new Quest.Stage("start","Hidden path","Dock",true,objectives,1,Quest.Conditions.NONE,
                0,false,"",List.of("end"),Map.of(),Quest.Reward.EMPTY);
        var end = new Quest.Stage("end","Go fishing","",false,objectives,1,Quest.Conditions.NONE,
                0,false,"",List.of(),Map.of(),Quest.Reward.EMPTY);
        var q = new Quest("test:path","River",objectives,Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY,1,List.of(start,end));
        when(manager.definitions()).thenReturn(List.of(q));
        var player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(manager.tracked(id)).thenReturn("");
        when(manager.state(id,q.id())).thenReturn(new QuestState(QuestState.Status.OFFERED,List.of(0),0,"start",1,0,List.of()));
        var canvas = mock(HubCanvas.class);
        when(canvas.width()).thenReturn(7);
        when(canvas.height()).thenReturn(5);
        var journal = new Journal(plugin);
        journal.begin(player,null);
        journal.render(canvas,player);
        var click = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(canvas).button(eq(0),eq(0),any(),click.capture());
        click.getValue().run();
        journal.render(canvas,player);
        verify(canvas).label(0,0,Component.text("River"));
        verify(canvas,never()).label(eq(0),eq(1),any());
        when(manager.state(id,q.id())).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(1),0,"start",1,0,List.of("end")));
        journal.render(canvas,player);
        verify(canvas).label(0,0,Component.text("River · Hidden path · Dock"));
        verify(canvas).button(eq(0),eq(1),eq(Component.text("Go fishing")),click.capture());
        click.getValue().run();
        verify(manager).choose(player,q.id(),"start","end");
    }
}
