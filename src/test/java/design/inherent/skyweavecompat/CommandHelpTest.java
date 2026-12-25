package design.inherent.skyweavecompat;

import net.minecraft.commands.Commands;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandHelpTest {
    @Test void deepHelpCannotWalkPastADeniedParent() {
        var root = Commands.literal("skyweave")
                .then(Commands.literal("islands").then(Commands.literal("here")))
                .then(Commands.literal("debug").requires(source -> false).then(Commands.literal("atlas")))
                .build();
        assertEquals("here", SkyweaveCommands.path(root, null, "islands here").getName());
        assertNull(SkyweaveCommands.path(root, null, "debug atlas"));
        assertNull(SkyweaveCommands.path(root, null, "prison node"));
    }
}
