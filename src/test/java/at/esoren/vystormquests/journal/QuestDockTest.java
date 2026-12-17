package at.esoren.vystormquests.journal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import Vystorm.vystorm_core.quest.*;
import Vystorm.vystorm_core.screen.DockColor;
import Vystorm.vystorm_core.screen.DockLine;
import java.util.*;
import org.junit.jupiter.api.Test;

class QuestDockTest {
    private static Quest quest(String id, int amount) {
        return new Quest(id,"T " + id,List.of(new Quest.Objective("kill","ZOMBIE",amount)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
    }

    @Test void trackedQuestComesFirstThenOtherAcceptedOnesCappedAtThree() {
        var manager = mock(QuestInterface.class);
        UUID id = UUID.randomUUID();
        var a = quest("q:a",5); var b = quest("q:b",5); var c = quest("q:c",5); var d = quest("q:d",5); var offered = quest("q:e",5);
        when(manager.definitions()).thenReturn(List.of(a,b,c,d,offered));
        when(manager.tracked(id)).thenReturn("q:c");
        for (var q : List.of(a,b,c,d)) when(manager.state(eq(id),eq(q.id()))).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(2),0));
        when(manager.state(eq(id),eq("q:e"))).thenReturn(new QuestState(QuestState.Status.OFFERED,List.of(0),0));
        var entries = QuestDock.entries(manager,id,(q,o) -> "Defeat zombie",q -> q.title());
        assertEquals(3,entries.size());
        assertEquals("T q:c",entries.get(0).title());
        assertEquals("T q:a",entries.get(1).title());
        assertEquals("Defeat zombie 2/5",entries.get(0).objective());
        assertEquals(0.4,entries.get(0).progress(),1e-9);
    }

    @Test void finishedObjectivesAreSkippedAndNoQuestsGiveNoEntries() {
        var manager = mock(QuestInterface.class);
        UUID id = UUID.randomUUID();
        var q = new Quest("q:x","X",List.of(new Quest.Objective("kill","ZOMBIE",2),new Quest.Objective("mine","COAL",4)),Quest.Kind.ONCE,"",0,Quest.Reward.EMPTY);
        when(manager.definitions()).thenReturn(List.of(q));
        when(manager.tracked(id)).thenReturn("");
        when(manager.state(id,"q:x")).thenReturn(new QuestState(QuestState.Status.ACCEPTED,List.of(2,1),0));
        var entries = QuestDock.entries(manager,id,(quest,o) -> o.type(),quest -> quest.title());
        assertEquals("mine 1/4",entries.get(0).objective());
        when(manager.state(id,"q:x")).thenReturn(new QuestState(QuestState.Status.COMPLETED,List.of(2,4),0));
        assertTrue(QuestDock.entries(manager,id,(quest,o) -> "",quest -> "").isEmpty());
    }

    @Test void onlyTheTileMatchingTheCountShowsAndEachQuestTakesTwoRows() {
        var entry = new QuestDock.Entry("Wheat","Stage 1","Deliver wheat 3/9",1.0 / 3);
        var two = List.of(entry,entry);
        assertTrue(QuestDock.view(two,1).isEmpty());
        assertTrue(QuestDock.view(two,3).isEmpty());
        var view = QuestDock.view(two,2);
        assertEquals(4,view.lines().size());
        var head = view.lines().get(0);
        assertEquals(DockColor.GOLD,((DockLine.Text) head.left().get(0)).colour());
        assertEquals(1,head.right().size());
        assertInstanceOf(DockLine.Bar.class,view.lines().get(1).left().get(0));
        assertTrue(QuestDock.view(List.of(),1).isEmpty());
    }

    @Test void missingObjectiveLeavesAnEmptyRowAndBlankStageNoRightText() {
        var view = QuestDock.view(List.of(new QuestDock.Entry("T","","",0)),1);
        assertEquals(2,view.lines().size());
        assertTrue(view.lines().get(0).right().isEmpty());
        assertTrue(view.lines().get(1).left().isEmpty());
    }
}
