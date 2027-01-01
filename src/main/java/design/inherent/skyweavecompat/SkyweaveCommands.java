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
                    .then(Commands.argument("subject", StringArgumentType.greedyString())
                            .suggests((ctx, builder) -> {
                                var source = ctx.getSource();
                                String typed=builder.getRemaining();
                                int cut=typed.lastIndexOf(' ')+1;
                                var parent=path(dispatcher.getRoot().getChild("skyweave"),source,typed.substring(0,cut).strip());
                                var tail=builder.createOffset(builder.getStart()+cut);
                                if(parent!=null) for(var child:parent.getChildren())
                                    if(visible(child,source)
                                            && child instanceof com.mojang.brigadier.tree.LiteralCommandNode<?>
                                            && child.getName().startsWith(tail.getRemaining()))tail.suggest(child.getName());
                                return tail.buildFuture();
                            })
                            .executes(ctx -> help(ctx.getSource(), StringArgumentType.getString(ctx,"subject")))));
        dispatcher.register(root);
    }

    private static boolean visible(CommandNode<CommandSourceStack> node, CommandSourceStack source) {
        return node.canUse(source) && !node.getName().equals("help");
    }

    public static boolean free(RegisterCommandsEvent event,String branch) {
        var root=event.getDispatcher().getRoot().getChild("skyweave");
        if(root==null || root.getChild(branch)==null)return true;
        com.mojang.logging.LogUtils.getLogger().warn("Skipped /skyweave {}. Another command owns this path.",branch);
        return false;
    }

    public static boolean admin(CommandSourceStack source) {
        return trusted(source, 3);
    }

    static boolean trusted(CommandSourceStack source, int level) {
        if (!source.hasPermission(level)) return false;
        if(source.getEntity()==null)return source.source==source.getServer();
        return source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && source.source==p
                && p.hasPermissions(level) && p.server.getPlayerList().getPlayer(p.getUUID())==p;
    }

    public static Component row(String label,Object value) {
        String text=String.valueOf(value);
        boolean wrap=label.length()+text.length()+4>52 || text.contains("\n") || label.contains("\n");
        return Component.literal("\n  "+label+(wrap ? "\n    " : "  ")).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(text.replace("\n","\n    ")).withStyle(ChatFormatting.WHITE));
    }

    static CommandNode<CommandSourceStack> path(CommandNode<CommandSourceStack> root,CommandSourceStack source,String subject) {
        if(root==null || !visible(root,source))return null;
        if(subject.isEmpty())return root;
        for(String name:subject.split(" +")) {
            root=root.getChild(name);
            if(root==null || !visible(root,source))return null;
        }
        return root;
    }

    public static int help(CommandSourceStack source,String subject) {
        var dispatcher=source.getServer().getCommands().getDispatcher();
        var branch=path(dispatcher.getRoot().getChild("skyweave"),source,subject.strip());
        if(branch==null) {
            source.sendFailure(Component.translatable("skyweave_compat.commands.unavailable"));
            return 0;
        }
        String prefix="/skyweave"+(subject.isEmpty()?"":" "+subject);
        var label=subject.isEmpty()?Component.translatableWithFallback("skyweave_compat.commands.title","Skyweave"):Component.literal(prefix);
        for(var node:branch.getChildren()) {
            if(!visible(node,source))continue;
            String usage=node.getUsageText();
            String text=prefix+" "+node.getName();
            if(node instanceof com.mojang.brigadier.tree.ArgumentCommandNode<?,?>) {
                label.append("\n  "+usage);continue;
            }
            boolean category=node.getChildren().stream().anyMatch(child->visible(child,source));
            String action=category?"/skyweave help "+text.substring("/skyweave ".length()):text;
            label.append("\n  ").append(Component.literal("["+usage+"]").withStyle(s->s.withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,action))));
            String hint=switch(text) {
                case "/skyweave islands" -> "Find the island here.";
                case "/skyweave prison" -> "Check your crossing and visits.";
                case "/skyweave structures" -> "Search for structures. Verification may save chunk data.";
                case "/skyweave wayfinder" -> "Check how to warp.";
                case "/skyweave settings" -> "Check effective limits.";
                case "/skyweave debug" -> "Review private survey commands. Atlas files include the world seed.";
                default -> "";
            };
            if(!hint.isBlank())label.append(usage.length()+hint.length()>48 ? "\n    "+hint : "  "+hint);
        }
        source.sendSuccess(()->label,false);return 1;
    }
}
