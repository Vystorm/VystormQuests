package at.esoren.vystormquests.catalog;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import Vystorm.vystorm_core.quest.Quest;

class QuestCatalogTest {
    @Test void starterOffersHaveValidChainsAndEnoughDailyChoicesForReroll() throws Exception {
        try (var stream = getClass().getResourceAsStream("/quests.yml")) {
            assertNotNull(stream);
            var yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(stream,StandardCharsets.UTF_8));
            var quests = QuestCatalog.read(yaml);
            assertTrue(quests.stream().filter(q -> q.kind() == Quest.Kind.DAILY).count() > 2);
            assertTrue(quests.stream().anyMatch(q -> q.kind() == Quest.Kind.WEEKLY));
            assertTrue(quests.stream().anyMatch(q -> !q.prerequisite().isEmpty()));
            assertTrue(quests.stream().filter(q -> !q.prerequisite().isEmpty())
                    .allMatch(q -> quests.stream().anyMatch(pre -> pre.id().equals(q.prerequisite()))));
        }
    }

    @Test void invalidBuiltInAndUndeliverableWildcardAreRejected() throws Exception {
        for (String type : java.util.List.of("delveir", "deliver")) {
            var yaml = new YamlConfiguration();
            yaml.loadFromString("quests:\n  test:\n    title: Test\n    objectives:\n      item:\n        type: " + type + "\n        target: '*'\n        amount: 2");
            assertThrows(IllegalArgumentException.class, () -> QuestCatalog.read(yaml),type);
        }
    }

    @Test void malformedCatalogFailsBeforeReplacingRegisteredQuests() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("quests:\n  bad:\n    kind: daily\n");
        assertThrows(IllegalArgumentException.class, () -> QuestCatalog.read(yaml));
    }

    @Test void syntaxErrorDisablesOnlyBrokenFileAndBranchesResolveByObjectiveId(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var folder = java.nio.file.Files.createDirectory(dir.resolve("quests"));
        java.nio.file.Files.writeString(folder.resolve("broken.yml"),"title: [");
        java.nio.file.Files.writeString(folder.resolve("path.yml"),"""
                title: Path
                version: 3
                stages:
                  start:
                    objectives:
                      stone: {type: mine, amount: 1}
                      fish: {type: fish, amount: 1}
                    require: any
                    outcomes: {fish: lake}
                  hill:
                    next: ''
                    objectives:
                      finish: {type: travel, amount: 1}
                  lake:
                    hidden: true
                    marker: docks
                    seconds: 60
                    on-timeout: reset
                    conditions: {level: 2, from: '22:00', until: '04:00'}
                    objectives:
                      finish: {type: fish, amount: 3}
                """);
        var errors = new java.util.ArrayList<String>();
        var loaded = QuestCatalog.load(dir,errors::add);
        assertEquals(1,errors.size());
        assertTrue(errors.getFirst().contains("broken.yml"));
        var q = loaded.getFirst();
        assertEquals(3,q.version());
        assertEquals("lake",q.stage("start").outcomes().get(1));
        assertEquals("hill",q.stage("start").next());
        assertTrue(q.stage("lake").hidden());
        assertTrue(q.stage("lake").reset());
    }
    @Test void malformedLegacySiblingStillLoadsHealthyQuests(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Files.writeString(dir.resolve("quests.yml"),"""
                quests:
                    bad:
                      title: [
                    'good':
                      title: Working
                      objectives:
                        step: {type: fish, amount: 1}
                """);
        var errors = new java.util.ArrayList<String>();
        assertEquals("quests:good",QuestCatalog.load(dir,errors::add).getFirst().id());
        assertFalse(errors.isEmpty());
    }

    @Test void eachStarterShipsAsAnIndependentEditorFile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var folder = java.nio.file.Files.createDirectory(dir.resolve("quests"));
        var aggregate = new YamlConfiguration();
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/quests.yml"),StandardCharsets.UTF_8)) {
            aggregate.load(reader);
        }
        var expected = QuestCatalog.read(aggregate);
        for (var quest : expected) {
            String name = quest.id().substring("quests:".length())+".yml";
            try (var resource = getClass().getResourceAsStream("/quests/"+name)) {
                assertNotNull(resource,name);
                java.nio.file.Files.copy(resource,folder.resolve(name));
            }
        }
        var errors = new java.util.ArrayList<String>();
        assertEquals(java.util.Set.copyOf(expected),java.util.Set.copyOf(QuestCatalog.load(dir,errors::add)));
        assertTrue(errors.isEmpty());
    }

    @Test void badTimeWindowIsSkippedWithAWarningAndTheQuestStaysValid(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var folder = java.nio.file.Files.createDirectory(dir.resolve("quests"));
        java.nio.file.Files.writeString(folder.resolve("night.yml"),"""
                title: Night
                stages:
                  watch:
                    objectives:
                      zombies: {type: kill, target: zombie, amount: 3}
                    conditions:
                      from: '25:00'
                      until: '06:00'
                """);
        var warnings = new java.util.ArrayList<String>();
        var quests = QuestCatalog.load(dir,warnings::add);
        assertEquals(1,quests.size(),String.valueOf(warnings));
        var conditions = quests.getFirst().stages().getFirst().conditions();
        assertNull(conditions.from());
        assertNull(conditions.until());
        assertEquals(1,warnings.size(),String.valueOf(warnings));
        assertTrue(warnings.getFirst().contains("25:00"),warnings.getFirst());
    }
}
