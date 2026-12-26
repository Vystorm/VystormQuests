package at.esoren.vystormquests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import Vystorm.vystorm_core.commands.CommandRegistration;
import Vystorm.vystorm_core.commands.CommandTesting;
import Vystorm.vystorm_core.lang.Lang;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

/** /quests through Core's command manager: routing, permissions and tab completion. */
class QuestsCommandTest {
    private static String read(String name) throws Exception {
        try (InputStream in = QuestsCommandTest.class.getResourceAsStream("/lang/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static CommandRegistration registration(QuestsRuntime runtime) throws Exception {
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.getName()).thenReturn("VystormQuests");
        Lang lang = Lang.create("VystormQuests", Map.of("en", read("en.yml"), "de", read("de.yml")));
        return CommandTesting.detached(plugin, lang, QuestsRuntime.commandSpec(runtime));
    }

    private static Player player(String... permissions) {
        Player p = mock(Player.class);
        when(p.locale()).thenReturn(Locale.US);
        when(p.getUniqueId()).thenReturn(UUID.randomUUID());
        when(p.hasPermission(anyString())).thenAnswer(i -> List.of(permissions).contains((String) i.getArgument(0)));
        return p;
    }

    @Test void playersSeeOnlyTheirSubcommandsAndAdminsAlsoReloadAndAdmin() throws Exception {
        var r = registration(null);
        var player = r.suggest(player("vystormquests.play"), "quests", new String[] {""});
        assertTrue(player.containsAll(List.of("open", "status")), String.valueOf(player));
        assertFalse(player.contains("reload"), String.valueOf(player));
        assertFalse(player.contains("admin"), String.valueOf(player));
        var admin = r.suggest(player("vystormquests.play", "vystormquests.admin"), "quests", new String[] {""});
        assertTrue(admin.containsAll(List.of("open", "status", "reload", "admin")), String.valueOf(admin));
        assertEquals(List.of("reload"), r.suggest(player("vystormquests.admin"), "quests", new String[] {"rel"}));
    }

    @Test void subcommandsRouteToTheRuntime() throws Exception {
        var runtime = mock(QuestsRuntime.class);
        var r = registration(runtime);
        var admin = player("vystormquests.play", "vystormquests.admin");
        r.execute(admin, "quests", new String[] {"status"});
        verify(runtime).status(admin);
        r.execute(admin, "quests", new String[] {"reload"});
        verify(runtime).reload(admin);
        r.execute(admin, "quests", new String[] {"admin"});
        verify(runtime).admin(admin);
        r.execute(admin, "quests", new String[] {});
        verify(runtime).openCommand(admin);
        var console = mock(ConsoleCommandSender.class);
        when(console.hasPermission(anyString())).thenReturn(true);
        r.execute(console, "quests", new String[] {});
        verify(runtime).status(console);
    }

    @Test void reloadNeedsTheAdminPermission() throws Exception {
        var runtime = mock(QuestsRuntime.class);
        var player = player("vystormquests.play");
        registration(runtime).execute(player, "quests", new String[] {"reload"});
        verify(runtime, never()).reload(any());
    }

    private static <T> T any() { return org.mockito.ArgumentMatchers.any(); }
}
