/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Embedded native endpoint for an owned server. No persistent ops or personal accounts. */
final class JourneyPlayer extends ServerPlayer {
    private int arranging;
    private Component authorResult=Component.empty();
    Component authorResult() { return authorResult; }

    // Court listings and private guide pages use different packet keys.
    private Component guide;
    private int guides;
    int guides() { return guides; }
    Component guide() { return guide; }

    private int respawns;
    int respawns() { return respawns; }
    private int acknowledgements;
    int acknowledgements() { return acknowledgements; }
    private final List<String> messages = new ArrayList<>();
    private final List<Component> replies=new ArrayList<>();
    private int decodedSystemPackets;
    int decodedSystemPackets() {return decodedSystemPackets;}
    List<Component> privateReplies() { return List.copyOf(replies); }
    private final List<String> statusReplies = new ArrayList<>();
    List<String> statusReplies() { return List.copyOf(statusReplies); }
    private final List<String> exitReplies = new ArrayList<>();
    List<String> exitReplies() { return List.copyOf(exitReplies); }
    int refusals() { return exitReplies.size()-statusReplies.size(); }

    private JourneyPlayer(MinecraftServer server, CommonListenerCookie cookie) {
        super(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
    }

    static JourneyPlayer login(MinecraftServer server, String name, UUID id) {
        var cookie = new CommonListenerCookie(new GameProfile(id, name), 0, ClientInformation.createDefault(),
                false, ConnectionType.NEOFORGE);
        var actor = new JourneyPlayer(server, cookie);
        ProbePlayers.login(server, cookie, actor);
        return actor;
    }

    @Override public int getPermissionLevel() { return arranging; }

    void beginOperator() { arranging=2; }

    void arrange(String command) throws Exception {
        arranging = command.contains("prison test return ") ? 3 : 2;
        if (server.getCommands().getDispatcher().execute(command, createCommandSourceStack()) != 1)
            throw new IllegalStateException("Arrangement command refused: " + command);
    }

    void endArrangement() {
        arranging = 0;
        if (hasPermissions(2) || gameMode.getGameModeForPlayer() != GameType.SURVIVAL || isSpectator())
            throw new IllegalStateException("Expected an unprivileged survival actor");
    }

    // Only the writer setup and the reader's vertical move at the saved
    // landing use this helper. The journey itself must go through Prison.
    void positionInOverworld(BlockPos target) {
        var level=serverLevel();
        if (level!=server.overworld() || level.getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4)==null)
            throw new IllegalStateException("Unprepared fixture position "+target);
        teleportTo(target.getX()+.5,target.getY(),target.getZ()+.5);
        level.getChunkSource().move(this);
        if (serverLevel()!=level || !blockPosition().equals(target))
            throw new IllegalStateException("Unexpected fixture position "+position());
    }

    void prepare(BlockPos above, int damage) {
        setGameMode(GameType.SURVIVAL);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        positionInOverworld(above);
        giveTestGear(damage);
    }

    // Discovery-only actors start at native world spawn. Do not reposition
    // them or touch an occupied slot to prepare the inventory witnesses.
    void equipAtSpawn(int damage) {
        endArrangement();
        if (serverLevel()!=server.overworld() || !getInventory().getItem(7).isEmpty()
                || !getItemBySlot(EquipmentSlot.HEAD).isEmpty())
            throw new IllegalStateException("Expected fresh survival actor at spawn");
        giveTestGear(damage);
    }

    private void giveTestGear(int damage) {
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.setDamageValue(damage);
        getInventory().setItem(7, tool);
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
    }

    void verifyGear(int damage) {
        var tool = getInventory().getItem(7);
        if (!tool.is(Items.IRON_PICKAXE) || tool.getDamageValue()!=damage || tool.getCount()!=1
                || !getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET))
            throw new IllegalStateException("Gear changed for " + getScoreboardName());
    }

    void walkTo(BlockPos destination) {
        endArrangement();
        var delta = Vec3.atBottomCenterOf(destination).subtract(position());
        if (Math.abs(delta.y)>.001 || delta.horizontalDistance()>3.1)
            throw new IllegalStateException("Expected a short level approach from " + position());
        move(MoverType.SELF,delta);
        if (!blockPosition().equals(destination)) throw new IllegalStateException("Obstructed approach " + position());
    }

    private int codecDifferences;
    private void codecDifference(Component raw,Component decoded,String before,String after) {
        if(++codecDifferences>8)throw new IllegalStateException("Too many packet normalization differences");
        var row=new com.google.gson.JsonObject();
        row.addProperty("actor",getUUID().toString());row.addProperty("canonicalBefore",before);
        row.addProperty("canonicalAfter",after);row.addProperty("before",raw.toString());row.addProperty("after",decoded.toString());
        row.addProperty("plainAuthorResult",plainAuthorResult(raw,decoded));
        if(raw.getContents() instanceof TranslatableContents text) {
            var types=new com.google.gson.JsonArray();
            for(var arg:text.getArgs())types.add(arg==null?"null":arg.getClass().getName());
            row.add("beforeArgumentTypes",types);
        }
        if(decoded.getContents() instanceof TranslatableContents text) {
            var types=new com.google.gson.JsonArray();
            for(var arg:text.getArgs())types.add(arg==null?"null":arg.getClass().getName());
            row.add("afterArgumentTypes",types);
        }
        String line=row+"\n";
        if(line.length()>32768)throw new IllegalStateException("Oversized packet normalization evidence");
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of(System.getProperty("neighbors.probe.prisonLifecycle"))
                    .resolve("packet-normalization.jsonl"),line,java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);
        } catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }
    private static boolean plainAuthorResult(Component raw,Component decoded) {
        if(!raw.getStyle().isEmpty() || !decoded.getStyle().isEmpty()
                || !raw.getSiblings().isEmpty() || !decoded.getSiblings().isEmpty()
                || !(raw.getContents() instanceof TranslatableContents before)
                || !(decoded.getContents() instanceof TranslatableContents after)
                || !before.getKey().equals("skyweave_prison.authoring.result") || !after.getKey().equals(before.getKey())
                || before.getFallback()!=null || after.getFallback()!=null
                || before.getArgs().length!=1 || after.getArgs().length!=1
                || !(before.getArgs()[0] instanceof Component literal) || !(after.getArgs()[0] instanceof String text))
            return false;
        return literal.getStyle().isEmpty() && literal.getSiblings().isEmpty()
                && literal.getContents().equals(Component.literal(text).getContents());
    }

    void drain() {
        var endpoint = (EmbeddedChannel)connection.getConnection().channel();
        endpoint.runPendingTasks();
        Object packet;
        while ((packet=endpoint.readOutbound())!=null) {
            if (packet instanceof ClientboundRespawnPacket) respawns++;
            if (packet instanceof ClientboundPlayerPositionPacket correction) {
                connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(correction.getId()));
                acknowledgements++;
            }
            if(packet instanceof ClientboundSystemChatPacket raw
                    && raw.content().getContents() instanceof TranslatableContents owned
                    && owned.getKey().startsWith("skyweave_prison.")
                    && !System.getProperty("neighbors.probe.prisonLifecycle","").isEmpty()) {
                // Use the real booted registry context. Never substitute a
                // hand-built decoded component for the native packet.
                var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),server.registryAccess());
                try {
                    var codec=ClientboundSystemChatPacket.STREAM_CODEC;
                    codec.encode(buffer,raw);
                    var decoded=codec.decode(buffer);
                    if(buffer.readableBytes()!=0 || decoded.overlay()!=raw.overlay())
                        throw new IllegalStateException("System packet overlay or trailing bytes changed");
                    if(!decoded.content().equals(raw.content())) {
                        String before=Component.Serializer.toJson(raw.content(),server.registryAccess());
                        String after=Component.Serializer.toJson(decoded.content(),server.registryAccess());
                        codecDifference(raw.content(),decoded.content(),before,after);
                        if(!before.equals(after) || !plainAuthorResult(raw.content(),decoded.content()))
                            throw new IllegalStateException("System chat changed across native packet codec");
                    }
                    packet=decoded;decodedSystemPackets++;
                } finally {buffer.release();}
            }
            if (packet instanceof ClientboundSystemChatPacket chat
                    && chat.content().getContents() instanceof TranslatableContents content
                    && content.getKey().startsWith("skyweave_prison.")) {
                replies.add(chat.content().copy());
                messages.add(content.getKey());
                String key=content.getKey().substring("skyweave_prison.".length());
                if ((key.equals("travel.no_pending") || key.equals("travel.cancelled"))
                        && (chat.overlay() || content.getArgs().length!=0))
                    throw new IllegalStateException("Unexpected cancellation reply format");
                if (key.startsWith("status.") || key.startsWith("travel.unvisited") || key.startsWith("travel.visit_required")) {
                    if (chat.overlay() || content.getArgs().length!=0)
                        throw new IllegalStateException("Unexpected exit message format");
                    exitReplies.add(key);
                }
                if (content.getKey().startsWith("skyweave_prison.status.")) {
                    statusReplies.add(content.getKey().substring("skyweave_prison.status.".length()));
                }
                if (content.getKey().equals("skyweave_prison.authoring.guide")) {
                    if (chat.overlay() || content.getArgs().length!=1
                            || !(content.getArgs()[0] instanceof Component page))
                        throw new IllegalStateException("Invalid room guide packet");
                    guides++;
                    guide=page;
                }
                if (content.getKey().equals("skyweave_prison.authoring.result") && content.getArgs().length==1
                        && content.getArgs()[0] instanceof Component result) authorResult=result;
            }
        }
    }

    int count(String suffix) {
        return Collections.frequency(messages,"skyweave_prison.travel."+suffix);
    }

    String feedback() { return messages.toString(); }

    void logOut() {
        arranging = 0;
        var endpoint = (EmbeddedChannel)connection.getConnection().channel();
        try { server.getPlayerList().remove(this); }
        finally { endpoint.finishAndReleaseAll(); }
    }
}
