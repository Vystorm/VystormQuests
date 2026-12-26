package at.esoren.vystormquests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

class RuntimeSafetyTest {
    @Test void badTimeZoneFallsBackToUtcWithAWarningNamingTheValue() {
        var warnings = new ArrayList<String>();
        assertEquals(ZoneId.of("UTC"), QuestsRuntime.zone("Mars/Olympus", warnings::add));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("Mars/Olympus"), warnings.getFirst());
        assertEquals(ZoneId.of("Europe/Berlin"), QuestsRuntime.zone("Europe/Berlin", warnings::add));
        assertEquals(ZoneId.of("UTC"), QuestsRuntime.zone(null, warnings::add));
        assertEquals(1, warnings.size(), "valid or missing values give no warning");
    }

    @Test void badResetTimeFallsBackToFourOClockWithAWarningNamingTheValue() {
        var warnings = new ArrayList<String>();
        assertEquals(LocalTime.of(4, 0), QuestsRuntime.resetTime("25:99", warnings::add));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("25:99"), warnings.getFirst());
        assertEquals(LocalTime.of(6, 30), QuestsRuntime.resetTime("06:30", warnings::add));
        assertEquals(LocalTime.of(4, 0), QuestsRuntime.resetTime(null, warnings::add));
        assertEquals(1, warnings.size());
    }

    @Test void rightClickOnABlockThatIsNoSignNeverLoadsItsState() {
        var runtime = new QuestsRuntime(mock(JavaPlugin.class));
        runtime.signs = type -> type.name().endsWith("_SIGN");
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.STONE);
        Location location = mock(Location.class);
        when(location.getBlock()).thenReturn(block);
        assertFalse(runtime.isBoard(location));
        verify(block, never()).getState();
        assertFalse(runtime.isBoard(null));
    }
}
