package at.esoren.vystormquests.journal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

class QuestBoardsTest {
    private static Location at(World world, double x, double y, double z) { return new Location(world,x,y,z); }

    @Test void serverWithoutBoardsIsBoardlessUntilOneIsMadeAndAgainWhenItGoes(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        var boards = new QuestBoards();
        boards.load(folder.resolve("boards.yml"),message -> fail(message));
        assertTrue(boards.none());
        boards.add(at(world,10.4,64,-3.2));
        assertFalse(boards.none());
        var file = folder.resolve("boards.yml");
        java.nio.file.Files.write(file,boards.changed());
        assertNull(boards.changed());
        var again = new QuestBoards();
        again.load(file,message -> fail(message));
        assertFalse(again.none(),"a board survives a restart");
        again.remove(at(world,10,64,-4));
        assertTrue(again.none(),"the same block, whatever the position inside it");
    }
    @Test void unreadableFileCountsAsBoardsAndIsNeverOverwritten(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = folder.resolve("boards.yml");
        java.nio.file.Files.writeString(file,"boards: [unclosed\n");
        var errors = new java.util.ArrayList<String>();
        var boards = new QuestBoards();
        boards.load(file,errors::add);
        assertEquals(1,errors.size());
        assertFalse(boards.none(),"without knowing, behave as with boards");
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        boards.add(at(world,1,2,3));
        assertNull(boards.changed());
    }
}
