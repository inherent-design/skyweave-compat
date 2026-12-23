package design.inherent.skyweavecompat.probe;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;

/** A help executor on a partially parsed root cannot establish command admission. */
final class PrisonCommandAssertions {
    static boolean denied(CommandDispatcher<CommandSourceStack> dispatcher,String command,CommandSourceStack source) {
        String canonical=command.startsWith("prison ")?"skyweave "+command:command;
        String alias=canonical.startsWith("skyweave prison ")?canonical.substring("skyweave ".length()):canonical;
        for(String input:List.of(canonical,alias)) {
            try { dispatcher.execute(input,source);return false; }
            catch(CommandSyntaxException expected) { }
        }
        return true;
    }
}
