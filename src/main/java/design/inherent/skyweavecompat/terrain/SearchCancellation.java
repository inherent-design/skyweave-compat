package design.inherent.skyweavecompat.terrain;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import design.inherent.reform.minecraft.command.SearchRecipient;
import design.inherent.skyweavecompat.SkyweaveCommands;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;

/** Preserve re:form's owner controls. Only an explicit, current job ID can authorize takeover. */
public final class SearchCancellation {
    private SearchCancellation() {}

    public record Active(UUID id, SearchRecipient owner, Runnable cancel) {}

    static boolean takeover(UUID current, UUID requested, boolean admin) {
        return admin && current != null && current.equals(requested);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> bind(
            LiteralArgumentBuilder<CommandSourceStack> branch, Function<CommandSourceStack, Active> active) {
        var cancel = branch.build().getChild("cancel");
        var exact = cancel.getChild("job").getCommand();
        var own = cancel.getCommand();
        return branch.then(Commands.literal("cancel")
                .executes(ctx -> {
                    var source = ctx.getSource();
                    var job = active.apply(source);
                    if (job != null && !job.owner.owns(source) && SkyweaveCommands.admin(source)) {
                        source.sendFailure(Component.literal("Include the job ID to cancel another operator’s search."));
                        return 0;
                    }
                    return own.run(ctx);
                })
                .then(Commands.argument("job", UuidArgument.uuid()).executes(ctx -> {
                    var source = ctx.getSource();
                    var job = active.apply(source);
                    if (job == null || job.owner.owns(source)
                            || !takeover(job.id, UuidArgument.getUuid(ctx, "job"), SkyweaveCommands.admin(source)))
                        return exact.run(ctx);
                    job.cancel.run();
                    source.sendSuccess(() -> Component.literal("Cancellation requested for search " + job.id + "."), false);
                    return 1;
                })));
    }
}
