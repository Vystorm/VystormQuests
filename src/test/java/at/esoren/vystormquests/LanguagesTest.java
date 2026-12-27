package at.esoren.vystormquests;

import at.esoren.vystormquests.catalog.QuestCatalog;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import java.util.*;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class LanguagesTest {
    private static YamlConfiguration load(String path) throws Exception {
        var stream = LanguagesTest.class.getResourceAsStream(path);
        assertNotNull(stream);
        try (var reader = new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }
    private static Set<String> arguments(String value) {
        return Pattern.compile("\\{[a-z]+}").matcher(value).results().map(r -> r.group()).collect(java.util.stream.Collectors.toSet());
    }
    @Test void allLocalesCoverStarterTitlesAndPreserveFormatArguments() throws Exception {
        var en = load("/lang/en.yml");
        for (var quest : QuestCatalog.read(load("/quests.yml"))) assertTrue(en.isString(quest.title().substring(1)));
        for (String code : List.of("de","fr","es","it","pt_br","ru","zh_cn","nl","pl","id","ja","ko","tr","vi","el")) {
            var lang = load("/lang/" + code + ".yml");
            assertEquals(en.getKeys(true),lang.getKeys(true),code);
            for (String key : en.getKeys(true)) {
                if (!en.isString(key)) continue;
                String value = lang.getString(key);
                assertEquals(arguments(en.getString(key)),arguments(value),code + "/" + key);
                if (code.equals("zh_cn")) assertTrue(value.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN),key);
            }
        }
    }
    /** Hub tab caption and the journal's kind words must fit their screen cells (tab was cut to "Quest jo…"). */
    @Test void tabCaptionAndKindWordsStayShort() throws Exception {
        for (String code : List.of("en","de","fr","es","it","pt_br","ru","zh_cn","nl","pl","id","ja","ko","tr","vi","el")) {
            var lang = load("/lang/" + code + ".yml");
            assertTrue(lang.getString("journal").codePointCount(0,lang.getString("journal").length()) <= 9,code + "/journal");
            for (String key : List.of("once","repeatable","daily","weekly")) {
                String value = lang.getString(key);
                assertTrue(value.codePointCount(0,value.length()) <= 11,code + "/" + key + " " + value);
            }
        }
    }
}
