/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** At rest, observe the real dispatcher separately from the six delivered
 * chat pages. The controller never reads these directions or sends a packet. */
final class PrisonTurnCheck implements CommandSource {
    private final List<Component> replies=new ArrayList<>();

    public void sendSystemMessage(Component message) { replies.add(message); }
    public boolean acceptsSuccess() { return true; }
    public boolean acceptsFailure() { return true; }
    public boolean shouldInformAdmins() { return false; }

    static void record(ServerPlayer player,int leg,JsonObject entry) {
        String target=leg<12 ? "hall" : leg<=19 ? "2" : leg<30 ? "2 back" : "hall back";
        String command="skyweave prison guide rooms 213 97 726 lower "+target+" next";
        var check=inspect(player,leg,command);
        entry.add("turnCheck",check);
        var links=check.getAsJsonObject("links");
        if (links.has("Turn back")) {
            String opposite=switch (target) {
                case "2" -> "2 back";
                case "2 back" -> "2";
                case "hall" -> "hall back";
                default -> "hall";
            };
            String other="skyweave prison guide rooms 213 97 726 lower "+opposite+" next";
            if (!links.get("Turn back").getAsString().equals("/"+other))
                throw new IllegalStateException("Unexpected reverse command");
            check.add("reverse",inspect(player,leg,other));
        }
    }

    private static JsonObject inspect(ServerPlayer player,int leg,String command) {
        var check=new JsonObject();
        check.addProperty("command",command);
        check.addProperty("tick",player.server.getTickCount());
        var sink=new PrisonTurnCheck();
        // The source origin must not stand in for the actual walker.
        var source=player.createCommandSourceStack().withSource(sink).withPosition(Vec3.ZERO);
        var dispatcher=player.server.getCommands().getDispatcher();
        try {
            if (!denied(dispatcher,command,source.withPermission(0))
                    || !denied(dispatcher,command,source.withPermission(1))
                    || dispatcher.execute(command,source.withPermission(2))!=1 || sink.replies.size()!=1
                    || !(sink.replies.getFirst().getContents() instanceof TranslatableContents content)
                    || !content.getKey().equals("skyweave_prison.authoring.guide")
                    || content.getArgs().length!=1 || !(content.getArgs()[0] instanceof Component body))
                throw new IllegalStateException("Invalid guide access or reply for "+command);
            check.addProperty("key",content.getKey());
            check.addProperty("body",body.getString());
            var links=new JsonObject();
            check.add("links",links);
            for (var row:body.getSiblings()) {
                var click=row.getStyle().getClickEvent();
                if (click==null) continue;
                if (click.getAction()!=ClickEvent.Action.SUGGEST_COMMAND || links.has(row.getString()))
                    throw new IllegalStateException("Unexpected turn link for "+command);
                links.addProperty(row.getString(),click.getValue());
            }
        } catch (CommandSyntaxException error) {
            throw new IllegalStateException("Turn command failed on leg "+leg,error);
        }
        return check;
    }
    private static boolean denied(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> dispatcher,
                                  String command,net.minecraft.commands.CommandSourceStack source) {
        for(String input:List.of(command,command.substring("skyweave ".length()))) {
            try { dispatcher.execute(input,source);return false; }
            catch(CommandSyntaxException expected) { }
        }
        return true;
    }

}
