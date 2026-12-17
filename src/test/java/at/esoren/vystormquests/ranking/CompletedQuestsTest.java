package at.esoren.vystormquests.ranking;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class CompletedQuestsTest {
    @Test void finishedQuestsRankPlayersAndSurviveARestart(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var counts = new CompletedQuests();
        UUID ann = UUID.randomUUID(), ben = UUID.randomUUID();
        counts.add(ann,"Ann"); counts.add(ben,"Ben"); counts.add(ben,"Ben");
        var file = folder.resolve("completed.yml");
        java.nio.file.Files.write(file,counts.changed());
        assertNull(counts.changed());
        var again = new CompletedQuests();
        again.load(file,message -> fail(message));
        assertEquals(List.of("Ben","Ann"),again.top(5).stream().map(r -> r.name()).toList());
        assertEquals(2,again.top(1).getFirst().value());
    }
}
