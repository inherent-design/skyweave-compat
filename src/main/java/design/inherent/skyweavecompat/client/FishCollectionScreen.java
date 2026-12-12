package design.inherent.skyweavecompat.client;

import com.wdiscute.starcatcher.data.FishCaughtCounter;
import com.wdiscute.starcatcher.fish.FishApi;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.guide.FishingGuideScreen;
import design.inherent.skyweavecompat.fishing.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Read-only extension of SC's collection. The original guide remains the owner of help, signing, tracking, and services. */
public final class FishCollectionScreen extends Screen {
    private record Entry(ResourceLocation key, FishProperties profile, String species, Component name) {}
    private final Screen parent;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, List<CompoundTag>> records = new HashMap<>();
    private final List<Button> rows = new ArrayList<>();
    private final Map<ResourceLocation, Button> rowByKey = new HashMap<>();
    private CompoundTag angler;
    private Button back, details;
    private EditBox search;
    private String query = "";
    private int scroll, detailScroll, selected, pendingOffset, ticks, sentAt, nextAt;
    private boolean detail, waiting, complete, unavailable, showDetails;
    private boolean focusDetail, focusList;

    public FishCollectionScreen(Screen parent) {
        super(text("collection")); this.parent = parent;
        var level = Minecraft.getInstance().level;
        if (level != null) for (var fp : FishApi.getFishes(level)) {
            if (!fp.hasGuideEntry()) continue;
            var item = fp.catchInfo().fish().toStack();
            if (!item.isEmpty()) entries.add(new Entry(FishApi.getKey(level, fp), fp,
                    BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), item.getHoverName()));
        }
        entries.sort(Comparator.comparing(value -> value.name.getString()));
    }

    public static void register() {
        FishCatchFeedback.register();
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (!(event.getScreen() instanceof FishingGuideScreen guide)) return;
            var button = Button.builder(text("collection"), ignored -> Minecraft.getInstance().setScreen(new FishCollectionScreen(guide)))
                    .bounds(8, 8, Math.min(150, guide.width - 16), 20).build();
            if (guide.signedGuide != null) {
                button.active = false;
                button.setTooltip(Tooltip.create(text("signed_records")));
            } else button.setTooltip(Tooltip.create(text("exact_records_help")));
            event.addListener(button);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            if (!(event.getScreen() instanceof FishingGuideScreen guide) || guide.signedGuide != null) return;
            var mc = Minecraft.getInstance();
            var note = mc.font.split(text("legacy_guide_note"), Math.max(80, guide.width - 16));
            int y = guide.height - note.size() * 10 - 3;
            for (var line : note) { event.getGuiGraphics().drawCenteredString(mc.font, line, guide.width / 2, y, 0xdddddd); y += 10; }
        });
        FishCollectionNetwork.client = (packet, source) -> {
            var mc = Minecraft.getInstance();
            if (mc.getConnection() == null || mc.getConnection().getConnection() != source || mc.player == null
                    || !(mc.screen instanceof FishCollectionScreen screen)) return;
            var page = packet.page();
            if (page == null || !mc.player.getUUID().equals(page.getUUID("owner"))
                    || !screen.waiting || packet.offset() != screen.pendingOffset) return;
            if (page.getBoolean("unknownSchema")) { screen.waiting = false; screen.complete = true; screen.unavailable = true; return; }
            var values = page.getList("records", Tag.TAG_COMPOUND);
            screen.angler = page.contains("angler", Tag.TAG_COMPOUND) ? page.getCompound("angler").copy() : null;
            for (int i = 0; i < values.size(); i++) {
                var row = values.getCompound(i);
                if (FishSpecimens.read(row.getCompound("longest")).isEmpty()
                        || FishSpecimens.read(row.getCompound("heaviest")).isEmpty()) continue;
                var list = screen.records.computeIfAbsent(row.getString("species"), ignored -> new ArrayList<>());
                if (list.size() < FishRecords.MAX_RECORDS) list.add(row.copy());
            }
            screen.waiting = false;
            int next = packet.offset() + 20;
            screen.complete = next >= page.getInt("total");
            screen.pendingOffset = next; screen.nextAt = screen.ticks + 6;
        };
    }

    private static Component text(String key, Object... args) { return Component.translatable("skyweave_compat.fishing." + key, args); }
    private boolean wide() { return width >= 560; }
    private int visible() { return Math.max(1, (height - 105) / 22); }
    private List<Entry> filtered() {
        String filter = query.toLowerCase(Locale.ROOT);
        return entries.stream().filter(row -> row.name.getString().toLowerCase(Locale.ROOT).contains(filter) || row.species.contains(filter)).toList();
    }

    @Override protected void init() {
        if (search == null) {
            search = new EditBox(font, 12, 34, 80, 20, text("search_collection"));
            search.setMaxLength(128); search.setValue(query);
            search.setResponder(value -> { query = value; scroll = 0; selected = 0; rebuildRows(); });
        }
        // Retain the actual edit owner, including its caret, selection, and horizontal view, across reflow.
        search.setWidth(Math.max(80, wide() ? width * 2 / 5 - 24 : width - 24));
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(text("native_guide"), ignored -> onClose()).bounds(12, height - 28, 120, 20).build());
        back = addRenderableWidget(Button.builder(text("back_list"), ignored -> {
            detail = false; rebuildRows(); focusList = true;
        }).bounds(width - 132, height - 28, 120, 20).build());
        details = addRenderableWidget(Button.builder(text("measurement_details"), ignored -> {
            showDetails = !showDetails; detailScroll = 0;
        }).bounds(wide() ? width - 132 : width - 264, height - 28, 120, 20).build());
        if (rows.isEmpty()) for (var entry : entries) {
            var row = Button.builder(entry.name, ignored -> {
                selected = filtered().indexOf(entry); detail = true; detailScroll = 0; rebuildRows();
                focusDetail = !wide();
            }).bounds(12, 62, 80, 20).build();
            row.setTooltip(Tooltip.create(Component.literal(entry.species)));
            rows.add(row); rowByKey.put(entry.key, row);
        }
        for (var row : rows) addRenderableWidget(row);
        rebuildRows();
        setInitialFocus(search);
    }

    private void rebuildRows() {
        // Keep the actual row/focus owners during wheel movement, filtering, and reflow; never re-reveal retained focus.
        for (var row : rows) row.visible = false;
        if (search == null) return;
        search.visible = wide() || !detail;
        var filtered = filtered();
        selected = Math.clamp(selected, 0, Math.max(0, filtered.size() - 1));
        scroll = Math.clamp(scroll, 0, Math.max(0, filtered.size() - visible()));
        back.active = !wide() && detail;
        back.visible = back.active;
        details.visible = wide() || detail;
        if (!wide() && detail) return;
        int listWidth = wide() ? width * 2 / 5 - 24 : width - 24;
        for (int i = scroll; i < Math.min(filtered.size(), scroll + visible()); i++) {
            var row = rowByKey.get(filtered.get(i).key);
            row.setX(12); row.setY(62 + (i - scroll) * 22); row.setWidth(listWidth); row.visible = true;
        }
    }

    @Override public void tick() {
        ticks++;
        // Screen.mouseClicked assigns its clicked row after the action. Transfer focus on the
        // following tick only for explicit list/detail navigation, never for retained scrolling.
        if (focusDetail) { focusDetail = false; setFocused(back); }
        if (focusList) {
            focusList = false;
            var filtered = filtered();
            setFocused(filtered.isEmpty() ? search : rowByKey.get(filtered.get(selected).key));
        }
        if (waiting && ticks - sentAt > 160) { waiting = false; unavailable = true; }
        if (!complete && !unavailable && !waiting && ticks >= nextAt) {
            var connection = minecraft.getConnection();
            if (connection == null || !connection.hasChannel(FishCollectionPacket.TYPE)) { unavailable = true; return; }
            waiting = true; sentAt = ticks;
            PacketDistributor.sendToServer(new FishCollectionPacket(pendingOffset, null));
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if ((!wide() && detail || wide() && x > width * 2 / 5) && y >= 30 && y < height - 38) {
            detailScroll = Math.max(0, detailScroll + (vertical < 0 ? 2 : vertical > 0 ? -2 : 0)); return true;
        }
        if (y < 58 || y > height - 38) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll += vertical < 0 ? 1 : vertical > 0 ? -1 : 0; rebuildRows(); return true;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (getFocused() != search && (key == 264 || key == 265 || key == 266 || key == 267 || key == 268 || key == 269)) {
            if (!wide() && detail) {
                detailScroll = Math.max(0, detailScroll + (key == 264 || key == 267 ? visible() : -visible())); return true;
            }
            var filtered = filtered();
            int delta = key == 264 ? 1 : key == 265 ? -1 : key == 267 ? visible() : -visible();
            selected = key == 268 ? 0 : key == 269 ? Math.max(0, filtered.size() - 1)
                    : Math.clamp(selected + delta, 0, Math.max(0, filtered.size() - 1));
            if (selected < scroll) scroll = selected;
            if (selected >= scroll + visible()) scroll = selected - visible() + 1;
            detailScroll = 0; rebuildRows();
            if (!filtered.isEmpty()) setFocused(rowByKey.get(filtered.get(selected).key));
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void resize(Minecraft mc, int w, int h) {
        var focused = getFocused(); super.resize(mc, w, h);
        if (focused != null && children().contains(focused)) setFocused(focused);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics, mouseX, mouseY, partial);
        super.render(graphics, mouseX, mouseY, partial);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xffffff);
        var filtered = filtered();
        if ((wide() || detail) && !filtered.isEmpty()) {
            var entry = filtered.get(selected);
            int left = wide() ? width * 2 / 5 + 8 : 12;
            int textWidth = width - left - 12;
            var lines = new ArrayList<Component>();
            graphics.renderItem(entry.profile.catchInfo().fish().toStack(), left, 34);
            graphics.drawString(font, entry.name, left + 24, 38, 0xffffff, false);
            var counter = FishCaughtCounter.get(minecraft.player, entry.key);
            lines.add(text("native_catches", counter == null ? 0 : counter.count()));
            lines.add(text("rarity", text("rarity." + entry.profile.rarity().getSerializedName())));
            if (angler != null) lines.add(text("angler_progress", angler.getInt("level"), angler.getInt("xp"), angler.getInt("catches"), angler.getInt("giants")));
            var epochs = records.getOrDefault(entry.species, List.of());
            if (epochs.isEmpty()) lines.add(text(unavailable ? "records_unavailable" : complete ? "no_exact_record" : "loading_records"));
            int set = 0;
            for (var row : epochs) {
                String revision = row.getString("profileHash");
                lines.add(text("record_set", ++set, row.getLong("count")));
                if (showDetails) lines.add(text("record_epoch", row.getString("model"), revision.substring(0, Math.min(8, revision.length())), row.getLong("count")));
                var longest = FishSpecimens.read(row.getCompound("longest")).orElseThrow();
                var heaviest = FishSpecimens.read(row.getCompound("heaviest")).orElseThrow();
                lines.add(text("longest", FishMeasurementFormat.number(longest.lengthCm())));
                lines.add(text("heaviest", FishMeasurementFormat.number(heaviest.pounds())));
                lines.add(text("distinct_records", longest.id().equals(heaviest.id()) ? text("same_specimen") : text("different_specimens")));
            }
            lines.add(text("native_services"));
            var wrapped = new ArrayList<net.minecraft.util.FormattedCharSequence>();
            for (var line : lines) wrapped.addAll(font.split(line, textWidth));
            int count = Math.max(1, (height - 102) / 12);
            detailScroll = Math.clamp(detailScroll, 0, Math.max(0, wrapped.size() - count));
            for (int i = detailScroll; i < Math.min(wrapped.size(), detailScroll + count); i++)
                graphics.drawString(font, wrapped.get(i), left, 60 + (i - detailScroll) * 12, 0xffffff, false);
        }
        graphics.drawString(font, text("collection_count", filtered.size()), 12, height - 42, 0xbfbfbf, false);
    }
    @Override protected void updateNarrationState(net.minecraft.client.gui.narration.NarrationElementOutput output) {
        super.updateNarrationState(output);
        var filtered = filtered();
        if (!filtered.isEmpty()) {
            var entry = filtered.get(Math.clamp(selected, 0, filtered.size() - 1));
            var description = entry.name.copy();
            for (var row : records.getOrDefault(entry.species, List.of())) {
                FishSpecimens.read(row.getCompound("longest")).ifPresent(value -> description.append(". ").append(text("longest", FishMeasurementFormat.number(value.lengthCm()))));
                FishSpecimens.read(row.getCompound("heaviest")).ifPresent(value -> description.append(". ").append(text("heaviest", FishMeasurementFormat.number(value.pounds()))));
            }
            output.add(net.minecraft.client.gui.narration.NarratedElementType.USAGE, description);
        }
    }
}
