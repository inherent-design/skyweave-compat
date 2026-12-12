package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.wdiscute.starcatcher.guide.FishingGuideScreen;
import design.inherent.skyweavecompat.client.FishCollectionScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Finite original-screen route/reflow observer; it neither awards nor substitutes a test collection implementation. */
final class FishingCollectionReview {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path output;
    private final JsonObject proof;
    private final net.minecraft.nbt.CompoundTag expectedRecords;
    private final design.inherent.skyweavecompat.fishing.FishSpecimen expectedCatch;
    private final int originalWidth, originalHeight, originalScale;
    private FishingGuideScreen parent;
    private FishCollectionScreen collection;
    private EditBox edit;
    private int stage = -2, ticks, at;
    private boolean pending, captured;
    FishingCollectionReview(Path output, JsonObject proof, String expectedRecords, String expectedCatch) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        this.output = output; this.proof = proof;
        this.expectedRecords = net.minecraft.nbt.TagParser.parseTag(expectedRecords);
        this.expectedCatch = design.inherent.skyweavecompat.fishing.FishSpecimens.read(net.minecraft.nbt.TagParser.parseTag(expectedCatch)).orElseThrow();
        int[] w = new int[1], h = new int[1];
        org.lwjgl.glfw.GLFW.glfwGetWindowSize(mc.getWindow().getWindow(), w, h);
        originalWidth = w[0]; originalHeight = h[0]; originalScale = mc.options.guiScale().get();
    }
    boolean tick() throws Exception {
        require(++ticks < 700, "Collection native review timed out");
        if (stage == -2 && ticks > 8) {
            var layer = com.wdiscute.starcatcher.guide.FishCaughtLayer.fish;
            var body = design.inherent.skyweavecompat.fishing.FishSpecimens.read(layer).orElseThrow();
            require(body.equals(expectedCatch), "Native catch overlay did not receive the actual server specimen");
            String expected = Component.translatable("skyweave_compat.fishing.catch_measurements",
                    Component.translatable("skyweave_compat.fishing.catch_length", Component.translatable("skyweave_compat.fishing.size_cm",
                            design.inherent.skyweavecompat.fishing.FishMeasurementFormat.number(body.lengthCm()))),
                    Component.translatable("skyweave_compat.fishing.catch_weight", Component.translatable("skyweave_compat.fishing.mass_lb",
                            design.inherent.skyweavecompat.fishing.FishMeasurementFormat.number(body.pounds())))).getString();
            String actual = com.wdiscute.starcatcher.guide.FishCaughtLayer.sizeAndWeight.getString();
            require(actual.equals(expected) && !actual.contains("skyweave_compat.") && !actual.contains("·"), "Catch overlay has untranslated or noncanonical measurements");
            require(actual.matches("Length [0-9]+\\.[0-9]{2} cm Weight [0-9]+\\.[0-9]{2} lb"), "Catch overlay does not match the selected player format");
            var colors = new java.util.ArrayList<Integer>();
            com.wdiscute.starcatcher.guide.FishCaughtLayer.sizeAndWeight.visit((style, text) -> {
                if (!text.isBlank()) {
                    int color = style.getColor() == null ? -1 : style.getColor().getValue();
                    if (colors.isEmpty() || colors.getLast() != color) colors.add(color);
                }
                return java.util.Optional.<Boolean>empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            require(colors.equals(java.util.List.of(0xaaaaaa, 0xffffff, 0xaaaaaa, 0xffffff)), "Catch labels/values do not retain gray/white styling: " + colors);
            proof.add("catchMeasurementColors", new com.google.gson.Gson().toJsonTree(colors));
            require(com.wdiscute.starcatcher.SCConfig.SHOW_CAUGHT_FISH_OVERLAY.get(), "Native catch overlay preference is off in this fixture");
            proof.addProperty("actualCatchName", com.wdiscute.starcatcher.guide.FishCaughtLayer.name.getString());
            proof.addProperty("actualCatchMeasurements", actual);
            proof.addProperty("exactCatchNoticeRoundTrip", true);
            capture("catch-two-line.png"); stage = -1; at = ticks;
        } else if (stage == -1 && captured && ticks - at > 5) {
            stage = 0;
        } else if (stage == 0) {
            mc.options.guiScale().set(2);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1600, 1000);
            parent = new FishingGuideScreen(BlockPos.ZERO, null); mc.setScreen(parent); stage = 1; at = ticks;
        } else if (stage == 1 && ticks - at > 15) {
            click(parent, button(parent, "collection"));
            require(mc.screen instanceof FishCollectionScreen, "Original SC guide button did not enter expanded collection");
            collection = (FishCollectionScreen) mc.screen; stage = 2; at = ticks;
        } else if (stage == 2 && ticks - at > 30) {
            require(mc.screen == collection, "Collection lifetime changed");
            var done = FishCollectionScreen.class.getDeclaredField("complete"); done.setAccessible(true);
            var unavailable = FishCollectionScreen.class.getDeclaredField("unavailable"); unavailable.setAccessible(true);
            require(!unavailable.getBoolean(collection), "Actual collection channel/records unavailable");
            if (!done.getBoolean(collection)) return false;
            var recordsField = FishCollectionScreen.class.getDeclaredField("records"); recordsField.setAccessible(true);
            @SuppressWarnings("unchecked") var actual = (java.util.Map<String, java.util.List<net.minecraft.nbt.CompoundTag>>) recordsField.get(collection);
            var expected = this.expectedRecords.getList("records", net.minecraft.nbt.Tag.TAG_COMPOUND);
            int compared = 0;
            for (int i = 0; i < expected.size(); i++) {
                var record = expected.getCompound(i);
                if (!record.getString("species").equals("tide:bluegill")) continue;
                var matching = actual.getOrDefault("tide:bluegill", java.util.List.of()).stream()
                        .filter(row -> row.getString("profileHash").equals(record.getString("profileHash"))).findFirst().orElseThrow();
                require(matching.getCompound("longest").equals(record.getCompound("longest"))
                        && matching.getCompound("heaviest").equals(record.getCompound("heaviest")), "Actual collection payload differs from the authoritative saved bodies");
                compared++;
            }
            require(compared > 0, "No actual saved bluegill record reached collection");
            proof.addProperty("exactServerRecordEpochsCompared", compared);
            edit = collection.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            edit.setValue("tide:bluegill"); edit.setCursorPosition(2); edit.setHighlightPos(1); collection.setFocused(edit);
            stage = 20; at = ticks;
        } else if (stage == 20 && ticks - at > 8) {
            capture("collection-wide.png"); stage = 3; at = ticks;
        } else if (stage == 3 && captured && ticks - at > 10) {
            int[] w = new int[1], h = new int[1]; org.lwjgl.glfw.GLFW.glfwGetWindowSize(mc.getWindow().getWindow(), w, h);
            int targetWidth = Math.max(320, (int) (420.0 * w[0] / collection.width));
            int targetHeight = Math.max(300, (int) (320.0 * h[0] / collection.height));
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), targetWidth, targetHeight); stage = 4; at = ticks;
        } else if (stage == 4 && ticks - at > 15) {
            require(mc.screen == collection && collection.width < 560, "Actual narrow window not admitted");
            require(collection.children().contains(edit) && edit.getValue().equals("tide:bluegill") && edit.getCursorPosition() == 2
                    && edit.getHighlighted().equals("i") && collection.getFocused() == edit, "Reflow lost original edit/caret/selection/focus");
            var row = collection.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(value -> value.visible && value.getY() >= 62 && value.getY() < collection.height - 42).findFirst().orElseThrow();
            click(collection, row); stage = 40; at = ticks;
        } else if (stage == 40 && ticks - at > 8) {
            require(collection.getFocused() instanceof net.minecraft.client.gui.components.AbstractWidget widget
                    && widget.visible && widget.active, "Actual detail navigation retained focus on an invisible control");
            capture("collection-narrow-detail.png"); stage = 5; at = ticks;
        } else if (stage == 5 && captured && ticks - at > 10) {
            click(collection, button(collection, "back_list")); edit.setValue(""); collection.setFocused(edit);
            for (int i = 0; i < 6; i++) require(collection.mouseScrolled(30, 90, 0, -1), "Native wheel callback was not consumed");
            var scroll = FishCollectionScreen.class.getDeclaredField("scroll"); scroll.setAccessible(true);
            proof.addProperty("wheelScroll", scroll.getInt(collection));
            require(scroll.getInt(collection) > 0, "Native wheel produced no list movement");
            stage = 6; at = ticks;
        } else if (stage == 6 && ticks - at > 25) {
            var scroll = FishCollectionScreen.class.getDeclaredField("scroll"); scroll.setAccessible(true);
            require(scroll.getInt(collection) == proof.get("wheelScroll").getAsInt(), "Retained focus repeatedly reset wheel scroll");
            capture("collection-narrow-list.png"); stage = 7; at = ticks;
        } else if (stage == 7 && captured && ticks - at > 10) {
            collection.onClose(); require(mc.screen == parent, "Parent guide instance was not retained");
            proof.addProperty("parentReturn", true); proof.addProperty("sameEditOwnerReflow", true);
            proof.addProperty("scope", "Original SC guide button, read-only collection, actual wide/narrow GLFW sizes, same search/caret/selection/focus, native wheel callback with 25 stable ticks, narrow detail/back and exact parent instance. No hardware-input or accessibility-tool claim.");
            mc.setScreen(null); mc.options.guiScale().set(originalScale);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), originalWidth, originalHeight);
            proof.addProperty("status", "PASS"); return true;
        }
        return false;
    }
    private Button button(net.minecraft.client.gui.screens.Screen screen, String key) {
        String label = Component.translatable("skyweave_compat.fishing." + key).getString();
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(value -> value.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }
    private static void click(net.minecraft.client.gui.screens.Screen screen, Button button) {
        require(button.active && button.visible && screen.mouseClicked(button.getX() + button.getWidth() / 2.,
                button.getY() + button.getHeight() / 2., 0), "Original screen mouse callback refused the visible action");
    }
    private void capture(String name) {
        require(!pending, "Overlapping collection capture"); pending = true; captured = false;
        Screenshot.grab(output.toFile(), name, mc.getMainRenderTarget(), ignored -> mc.execute(() -> {
            require(Files.isRegularFile(output.resolve("screenshots").resolve(name)), "Missing collection screenshot"); pending = false; captured = true;
        }));
    }
    void restore() {
        mc.setScreen(null); mc.options.guiScale().set(originalScale);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), originalWidth, originalHeight);
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
