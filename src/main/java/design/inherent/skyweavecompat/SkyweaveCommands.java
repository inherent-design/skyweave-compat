package design.inherent.skyweavecompat;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Help follows the installed dispatcher, including optional modules and the caller's permissions. */
public final class SkyweaveCommands {
    private SkyweaveCommands() {}

    public static void register(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        var root = Commands.literal("skyweave");
        var existing = dispatcher.getRoot().getChild("skyweave");
        if (existing == null || existing.getCommand() == null)
            root.executes(ctx -> help(ctx.getSource(), ""));
        if (existing == null || existing.getChild("help") == null)
            root.then(Commands.literal("help").executes(ctx -> help(ctx.getSource(), ""))
                    .then(Commands.argument("subject", StringArgumentType.word())
                            .suggests((ctx, builder) -> {
                                var source = ctx.getSource();
                                for (var node : dispatcher.getRoot().getChild("skyweave").getChildren())
                                    if (visible(node, source) && node.getName().startsWith(builder.getRemaining()))
                                        builder.suggest(node.getName());
                                return builder.buildFuture();
                            })
                            .executes(ctx -> help(ctx.getSource(), StringArgumentType.getString(ctx,"subject")))));
        dispatcher.register(root);
    }

    private static boolean visible(CommandNode<CommandSourceStack> node, CommandSourceStack source) {
        return node.canUse(source) && !node.getName().equals("help");
    }

    public static int help(CommandSourceStack source, String subject) {
        var root = source.getServer().getCommands().getDispatcher().getRoot().getChild("skyweave");
        var branch = subject.isEmpty() ? root : root.getChild(subject);
        if (branch == null || !visible(branch, source)) {
            source.sendFailure(Component.translatable("skyweave_compat.commands.unavailable"));
            return 0;
        }
        var label = subject.isEmpty() ? Component.translatableWithFallback("skyweave_compat.commands.title", "Skyweave") : Component.literal("/skyweave " + subject);
        for (var node : branch.getChildren()) {
            if (!visible(node, source)) continue;
            String command = "/skyweave " + (subject.isEmpty() ? "" : subject + " ") + node.getName();
            label.append(" ").append(Component.literal("[" + node.getName() + "]").withStyle(s -> s
                    .withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))));
        }
        source.sendSuccess(() -> label, false);
        return 1;
    }
}
