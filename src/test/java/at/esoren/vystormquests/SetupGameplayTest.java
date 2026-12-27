package at.esoren.vystormquests;

import static org.junit.jupiter.api.Assertions.*;

import Vystorm.vystorm_core._uiMethods.settings.SetupDefinition;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * T-364 (0.2.0): the new master switch quests.enabled (missing = on, so 0.1.0 servers keep their quests) and the new
 * setup.yml (group B: intro + gameplay), parsed with Core's own parser against the shipped config.yml.
 */
class SetupGameplayTest {
    private static SetupDefinition.Target t(String path) { return new SetupDefinition.Target("config.yml", path); }

    @Test void givenShippedSetup_whenParsedByCore_thenTheQuestSwitchIsDeclaredAndStartsOff() throws Exception {
        var gameplay = SetupDefinition.fromResources(Path.of("src/main/resources")).gameplay();
        assertTrue(gameplay.declared());
        assertEquals(Set.of(t("quests.enabled")), gameplay.switches());
        assertEquals(false, gameplay.inertValues().get(t("quests.enabled")));
        for (String stays : List.of("tracked-line", "personal-rotation", "daily-reroll", "party-share"))
            assertFalse(gameplay.inertValues().containsKey(t(stays)), stays + " only refines quests");
        assertEquals(true, gameplay.values(gameplay.groupsOf("all"), target -> Boolean.TRUE).get(t("quests.enabled")));
        for (var group : gameplay.groups())
            for (String code : List.of("en", "de", "fr", "es", "it", "pt_br", "ru", "zh_cn", "nl", "pl", "id", "ja", "ko", "tr", "vi", "el")) {
                assertFalse(group.label().getOrDefault(code, "").isBlank(), group.id() + " label " + code);
                assertFalse(group.description().getOrDefault(code, "").isBlank(), group.id() + " description " + code);
            }
    }

    @Test void givenConfigWithoutTheKey_whenRead_thenQuestsStayOn() throws Exception {
        var old = new YamlConfiguration();
        old.loadFromString("accept-limit: 5\ndaily-slots: 2\n");
        assertTrue(QuestsRuntime.enabled(old), "0.1.0 configs have no quests.enabled");
        var off = new YamlConfiguration();
        off.loadFromString("quests:\n  enabled: false\n");
        assertFalse(QuestsRuntime.enabled(off));
        var on = new YamlConfiguration();
        on.loadFromString("quests:\n  enabled: true\n");
        assertTrue(QuestsRuntime.enabled(on));
    }
}
