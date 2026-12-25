package design.inherent.skyweavecompat;

import com.mojang.brigadier.CommandDispatcher;
import design.inherent.skyweavecompat.client.flashback.RecordingRecoveryControls;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecordingCommandsTest {
    @Test void retiredNamesRejectLocalInputsWithoutClaimingOtherCommands() {
        assertTrue(RecordingRecoveryControls.retired("skyweave_recording_status"));
        assertTrue(RecordingRecoveryControls.retired("skyweave_recording_recovery retry private-id"));
        assertFalse(RecordingRecoveryControls.retired("skyweave_recording_recovery_other"));
        assertFalse(RecordingRecoveryControls.retired("skyweave recording recovery status"));
        assertFalse(RecordingRecoveryControls.retired("skyweave prison status"));
    }

    @Test void localRecordingConsumesMalformedInputButLeavesServerBranchesAlone() {
        var commands = new CommandDispatcher<CommandSourceStack>();
        RecordingRecoveryControls.register(commands);
        for (String tail : List.of("", " status", " details", " recovery retry", " recovery archive id",
                " recovery discard-memory wrong id", " typo sensitive", " status bad")) {
            var parsed = commands.parse("skyweave recording" + tail, null);
            assertFalse(parsed.getReader().canRead(), tail);
            assertNotNull(parsed.getContext().getCommand(), tail);
        }
        for (String server : List.of("skyweave", "skyweave islands", "skyweave prison enter",
                "skyweave settings search reload-live", "skyweave wayfinder warp")) {
            assertNull(commands.parse(server, null).getContext().getCommand(), server);
        }
    }
}
