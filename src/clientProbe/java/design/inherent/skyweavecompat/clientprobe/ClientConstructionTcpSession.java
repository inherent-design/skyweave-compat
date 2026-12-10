package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Original loopback connection, codec and projected client state; never calls a server handler. */
final class ClientConstructionTcpSession {
    private static final BlockPos AT = new BlockPos(6, 83, 0);
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root;
    private final JsonObject marker, report = new JsonObject();
    private final boolean cnm;
    private final boolean history;
    private final JsonArray rows = new JsonArray(), readiness = new JsonArray();
    private int readinessAt = -100;
    private int ticks, sent = -1, acknowledged = -1;
    private boolean focused, connecting, disconnected, finished;

    ClientConstructionTcpSession() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.constructionTcpRoot")).toRealPath(); marker = read(root.resolve("pair-request.json"));
            cnm = marker.has("packetFamily") && marker.get("packetFamily").getAsString().equals("cnm");
            history = marker.has("packetFamily") && marker.get("packetFamily").getAsString().equals("effortless");
            require(!marker.has("packetFamily") || cnm || history, "Unknown selected TCP packet family");
            require(marker.get("owner").getAsString().equals("construction7-tcp") && marker.get("sessionId").getAsString().matches("[0-9a-f]{32}"), "Foreign construction pair");
            require(Path.of(marker.get("benchRoot").getAsString()).toRealPath().equals(mc.gameDirectory.toPath().toRealPath()), "Foreign client directory");
            require(marker.get("port").getAsInt() >= 1024 && marker.get("port").getAsInt() <= 65535, "Invalid loopback port");
            report.addProperty("sessionId", marker.get("sessionId").getAsString()); report.addProperty("pid", ProcessHandle.current().pid()); report.add("cases", rows); report.add("readiness", readiness);
            report.addProperty("scope", "Native loopback ConnectScreen/custom-payload codec/actual connected client projection and disconnect. No physical symbol menu, hardware gesture, WAN, or other packet-family acceptance");
            if (cnm) report.addProperty("scope", "Native loopback connection and original CNM transport/codec/held-item projection; no physical shape UI or Effortless acceptance");
            if (history) report.addProperty("scope", "Native Effortless placement/undo/redo transport, projected material/block outcomes and actual disconnect; no physical build UI or named-BE/offset acceptance");
        } catch (Exception e) { throw new IllegalStateException("Construction TCP client admission", e); }
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post ignored) {
        if (finished) return;
        try {
            require(++ticks <= 9000, "Construction TCP client tick deadline"); authorized();
            if (Files.isRegularFile(root.resolve("server-result.json"))) {
                var server = read(root.resolve("server-result.json"), 65536);
                require(!server.has("error"), "Server fixture failed: " + (server.has("error") ? server.get("error") : "unknown"));
            }
            if (!connecting && mc.getOverlay() == null && mc.screen instanceof TitleScreen title) {
                if (!focused) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focused = true; return; }
                if (!mc.isWindowActive()) return;
                String address = "127.0.0.1:" + marker.get("port").getAsInt();
                ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(address), new ServerData("Owned construction TCP fixture", address, ServerData.Type.OTHER), false, null);
                connecting = true; return;
            }
            require(!(mc.screen instanceof DisconnectedScreen), "Construction TCP connection ended early");
            if (disconnected) {
                require(mc.level == null && mc.getConnection() == null && mc.getSingleplayerServer() == null, "Departed client retained its connection");
                if (!Files.isRegularFile(root.resolve("server-closed.json"))) return;
                var closed = read(root.resolve("server-closed.json")); require(closed.get("exit").getAsInt() == 0 && closed.get("sessionId").equals(marker.get("sessionId")), "Server did not close normally");
                var server = read(root.resolve("server-result.json"), 65536); require(server.get("passed").getAsBoolean() && rows.size() == 6, "Incomplete paired results");
                report.addProperty("nativeDisconnect", true); report.add("serverClosed", closed); report.addProperty("passed", true); finish(null); return;
            }
            if (Files.isRegularFile(root.resolve("server-state.json")) && ticks - readinessAt >= 40 && readiness.size() < 48) {
                var pending = read(root.resolve("server-state.json"));
                if (pending.get("phase").getAsString().equals("ready")) {
                readinessAt = ticks;
                var sample = new JsonObject(); sample.addProperty("clientTick", ticks); sample.add("ordinal", pending.get("ordinal")); sample.add("phase", pending.get("phase"));
                sample.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName()); sample.addProperty("overlay", mc.getOverlay() == null ? "none" : mc.getOverlay().getClass().getName());
                sample.addProperty("focused", mc.isWindowActive()); sample.addProperty("connection", mc.getConnection() != null); sample.addProperty("sent", sent); sample.addProperty("acknowledged", acknowledged);
                if (mc.player != null) { sample.addProperty("selected", mc.player.getInventory().selected); sample.addProperty("hand", mc.player.getMainHandItem().isEmpty() ? "empty" : mc.player.getMainHandItem().save(mc.player.registryAccess()).toString()); sample.addProperty("menu", mc.player.containerMenu.getClass().getName()); sample.addProperty("position", mc.player.position().toString()); }
                readiness.add(sample);
                }
            }
            if (mc.player == null || mc.level == null || mc.getConnection() == null || mc.getOverlay() != null || mc.screen != null) return;
            require(mc.isWindowActive(), "Construction TCP client lost focus"); require(mc.getSingleplayerServer() == null, "Integrated server is not TCP evidence");
            require(mc.getCurrentServer() != null && mc.getCurrentServer().ip.equals("127.0.0.1:" + marker.get("port").getAsInt()), "Foreign server connection");
            var state = read(root.resolve("server-state.json")); require(state.get("sessionId").equals(marker.get("sessionId")), "Foreign server state");
            int ordinal = state.get("ordinal").getAsInt(); String phase = state.get("phase").getAsString();
            if (phase.equals("ready") && sent < ordinal) {
                require(ordinal == acknowledged + 1 && ordinal < 6, "Unexpected server case sequence");
                var expected = state.getAsJsonObject("state");
                if (!BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString().equals(expected.get("tool").getAsString())
                        || mc.player.getMainHandItem().getDamageValue() != 0 || mc.player.getInventory().selected != 0) return;
                if (cnm && mc.player.isSpectator() != state.get("mode").getAsString().equals("spectator")) return;
                if (history && (!mc.gameMode.getPlayerMode().getName().equals(expected.get("gameMode").getAsString())
                        || !mc.player.getMainHandItem().save(mc.level.registryAccess()).toString().equals(expected.get("heldStack").getAsString()))) return;
                draw(); sent = ordinal;
            } else if (phase.equals("observed") && acknowledged < ordinal) {
                require(sent == ordinal && ordinal == acknowledged + 1, "Native result without the matching sent payload");
                var expected = state.getAsJsonObject("state"); String block = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(AT).getBlock()).toString();
                if (!block.equals(expected.get("block").getAsString()) || mc.player.getMainHandItem().getDamageValue() != expected.get("damage").getAsInt()) return;
                if ((cnm || history) && !mc.player.getMainHandItem().save(mc.level.registryAccess()).toString().equals(expected.get("heldStack").getAsString())) return;
                if (history && !mc.level.getBlockState(AT).toString().equals(expected.get("nativeState").getAsString())) return;
                var ack = new JsonObject(); ack.addProperty("sessionId", marker.get("sessionId").getAsString()); ack.addProperty("pid", ProcessHandle.current().pid());
                ack.addProperty("ordinal", ordinal); ack.addProperty("tcp", true); ack.addProperty("block", block); ack.addProperty("damage", mc.player.getMainHandItem().getDamageValue()); ack.addProperty("actor", mc.player.getUUID().toString());
                if (cnm || history) ack.addProperty("heldStack", mc.player.getMainHandItem().save(mc.level.registryAccess()).toString());
                if (history) ack.addProperty("nativeState", mc.level.getBlockState(AT).toString());
                write(root.resolve("client-ack.json"), ack); rows.add(state.deepCopy()); acknowledged = ordinal;
            } else if (phase.equals("done")) {
                require(acknowledged == 5 && rows.size() == 6, "Premature server completion");
                mc.level.disconnect(); mc.disconnect(new TitleScreen()); mc.setScreen(new TitleScreen()); disconnected = true;
            }
        } catch (Throwable error) { finish(error); }
    }

    private void draw() throws Exception {
        if (history) {
            String mode = read(root.resolve("server-state.json")).get("mode").getAsString();
            if (mode.equals("place")) ConstructionEffortlessProbe.place();
            else ConstructionEffortlessProbe.history(mode.endsWith("redo"));
            return;
        }
        if (cnm) {
            var state = read(root.resolve("server-state.json")); String mode = state.get("mode").getAsString();
            int shape = dev.tazer.clutternomore.shape.ShapeMap.getShapes(net.minecraft.world.item.Items.OAK_PLANKS).indexOf(net.minecraft.world.item.Items.OAK_SLAB);
            require(shape >= 0, "Native synchronized oak slab shape absent");
            var packet = new dev.tazer.clutternomore.network.ChangeShape(mode.equals("stale-menu") ? 12345 : 0,
                    mode.equals("stale-menu") ? 36 : dev.tazer.clutternomore.network.ChangeShape.HELD, mode.equals("negative-index") ? -1 : shape);
            dev.tazer.clutternomore.network.ClutterNoMoreNetwork.sendToServer(dev.tazer.clutternomore.network.ClutterNoMoreNetwork.CHANGE_SHAPE, packet);
            return;
        }
        String base = "io.github.mortuusars.chalk.";
        var symbolType = Class.forName(base + "world.chalk.symbol.MarkSymbol");
        var symbol = symbolType.getMethod("getOrThrow", RegistryAccess.class, ResourceKey.class).invoke(null, mc.level.registryAccess(), symbolType.getField("DOT").get(null));
        var contextType = Class.forName(base + "world.chalk.MarkDrawingContext");
        var context = contextType.getConstructor(InteractionHand.class, Vec3.class, BlockPos.class, Direction.class).newInstance(InteractionHand.MAIN_HAND, new Vec3(6.5, 83, .5), AT, Direction.UP);
        var payload = Class.forName(base + "network.packet.serverbound.DrawMarkServerboundPacket").getConstructor(Holder.class, contextType).newInstance(symbol, context);
        require(payload instanceof CustomPacketPayload, "Native Chalk payload codec contract changed");
        net.neoforged.neoforge.network.PacketDistributor.sendToServer((CustomPacketPayload) payload);
    }
    private void authorized() throws Exception { var lease = read(root.resolve("desktop-control.json")); require(lease.get("sessionId").equals(marker.get("sessionId")) && lease.get("allowed").getAsBoolean() && lease.get("expiresEpochMillis").getAsLong() > System.currentTimeMillis(), "Construction TCP desktop access expired"); }
    private void finish(Throwable error) { if (finished) return; finished = true; try { if (error != null) { report.addProperty("passed", false); report.addProperty("error", error.toString()); } write(root.resolve("client-result.json"), report); } catch (Exception e) { throw new IllegalStateException(e); } finally { mc.stop(); } }
    private static JsonObject read(Path p) throws Exception { return read(p, 8192); }
    private static JsonObject read(Path p, int limit) throws Exception { require(Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && Files.size(p) <= limit, "Missing bounded regular fixture JSON: " + p.getFileName()); return JsonParser.parseString(Files.readString(p)).getAsJsonObject(); }
    private static void write(Path path, JsonObject value) throws Exception { var next = path.resolveSibling(path.getFileName() + ".tmp"); Files.writeString(next, value + "\n"); Files.move(next, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
