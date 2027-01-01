package design.inherent.skyweavecompat.terrain;

import design.inherent.skyweavecompat.prison.RegionalPrison;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.VisitPolicy;
import design.inherent.skyweaveprison.world.VisitSweep;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IslandAccessTest {
    private final Object binding = new Object();
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final CompoundTag reply = new CompoundTag();

    private static Map<String,String> option(String origin,String water) {
        return Map.of("profile","classic","origin",origin,"landscape","PLAIN","water",water);
    }

    private IslandAccess open() {
        return new IslandAccess(Map.of("anchors", List.of(option("JUNCTION","NONE"), option("GROUP_SITE","NONE"), option("JOINED_WATER","MARINE")), "families", Map.of("example:hut", "swamp_huts"), "binding", binding, "minY", -128, "maxY", 768,
                "active", (BooleanSupplier) active::get,
                "mains", (BiFunction<BoundingBox,Integer,CompoundTag>) (box, cap) -> reply,
                "floors", (BiFunction<Integer,Integer,CompoundTag>) (x, z) -> reply,
                "column", (Function<BlockPos,CompoundTag>) p -> reply,
                "mining", (Function<BlockPos,CompoundTag>) p -> reply));
    }

    @Test void searchOnlyOffersCompatibleUnusedFilters() {
        var ids = List.of(
                new IslandAccess.Anchor("a:land","JUNCTION","PLAIN","NONE"),
                new IslandAccess.Anchor("a:both","JUNCTION","PLAIN","NONE"),
                new IslandAccess.Anchor("a:both","JUNCTION","SPRINGS","SPRINGS"),
                new IslandAccess.Anchor("a:sea","JOINED_WATER","PLAIN","MARINE"));
        assertEquals(List.of("profile=a:both", "profile=a:land"),
                RegionalLocator.Filter.suggestions("origin=junction profile=a:", ids));
        assertEquals(List.of("origin=joined_water"), RegionalLocator.Filter.suggestions("profile=a:sea o", ids));
        assertEquals(List.of(), RegionalLocator.Filter.suggestions("water=none water=", ids));
        assertEquals(List.of("landscape=springs", "origin=junction"),
                RegionalLocator.Filter.suggestions("profile=a:both water=springs ", ids));
        assertEquals(List.of(), RegionalLocator.Filter.suggestions("profile=foreign:missing ", ids));
        assertFalse(RegionalLocator.Filter.parse("profile=a:land water=marine").possible(ids));
        assertTrue(RegionalLocator.Filter.parse("landscape=springs profile=a:both").possible(ids));
        assertFalse(RegionalLocator.Filter.parse("landscape=springs water=none").possible(ids));
        for (String raw : List.of("water=springs water=none","origin=","marine=false","foo=bar","water=A"))
            assertThrows(IllegalArgumentException.class, () -> RegionalLocator.Filter.parse(raw));
        var view = open();
        assertEquals(3, view.anchors().size());
        active.set(false);
        assertThrows(IslandAccess.Unavailable.class, view::anchors);
    }

    @Test void resultAndCoordinatesDraftTravelButDetailsInspects() {
        // Constructing SHOW_TEXT also bootstraps the item registry in a loaded game.
        var hints = new java.util.ArrayList<String>();
        var result = RegionalLocator.result(new BlockPos(-103, 205, 119), "6.0.0", "BROKEN_REEF", 4096, "SW", hint -> {
            hints.add(hint.getString());
            return null;
        });
        assertEquals(2, hints.size());
        assertTrue(hints.getFirst().contains("/tp @s -103 205 119"));
        assertTrue(hints.getLast().contains("6.0.0"));
        var content = (net.minecraft.network.chat.contents.TranslatableContents)result.getContents();
        var coords = (net.minecraft.network.chat.Component)content.getArgs()[0];
        var details = result.getSiblings().getLast();
        for (var part : List.of(result, coords, details)) {
            var click = part.getStyle().getClickEvent();
            assertEquals(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, click.getAction());
            assertEquals(part == details ? "/skyweave islands cluster 6.0.0" : "/tp @s -103 205 119", click.getValue());
        }
        assertTrue(result.getString().contains("broken reef"));
        assertTrue(result.getString().contains("4096 blocks SW"));
        assertTrue(result.getString().lines().allMatch(line -> line.length() <= 60));
    }

    @Test void centerIsAnEditableDraft() {
        var event = RegionalLocator.travelSuggestion(new BlockPos(103, 205, -119));
        assertEquals(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, event.getAction());
        assertEquals("/tp @s 103 205 -119", event.getValue());
    }

    private static CompoundTag row(int member, int bottom, int end) {
        var row = new CompoundTag();
        row.putLong("cluster", -1L);
        row.putInt("member", member);
        row.putInt("fragment", 0);
        row.putBoolean("fringe", false);
        row.putString("material", "SOLID");
        row.putString("profile", "classic");
        row.putString("role", member == 0 ? "ANCHOR" : "SATELLITE");
        row.putIntArray("center", new int[]{-2, end - 5, 1});
        row.putInt("min", bottom);
        row.putInt("end", end);
        row.putInt("reference", 64);
        row.putInt("depth", 140);
        row.putString("source", "junction/a");
        row.putString("origin", "JUNCTION");
        row.putString("landscape", "PLAIN");
        row.putString("water", "NONE");
        row.putString("pattern", "STACK");
        row.putIntArray("parent", new int[]{-2, end - 5, 1});
        row.putIntArray("bounds", new int[]{-20, bottom, -20, 20, end, 20});
        return row;
    }

    @Test void distinguishUnsupportedRetiredAndIncompleteFromEmpty() {
        var access = open();
        assertTrue(access.sameProvider(open()));
        assertEquals(Map.of("example:hut", "swamp_huts"), access.families());
        assertEquals(IslandAccess.Reason.PROVIDER_FAILURE,
                assertThrows(IslandAccess.Unavailable.class, () -> access.floors(0, 0)).reason);
        reply.put("rows", new ListTag());
        assertTrue(access.mains(0, 0, 1, 1, 0).isEmpty());
        reply.putString("unavailable", "BUDGET");
        assertEquals(IslandAccess.Reason.BUDGET,
                assertThrows(IslandAccess.Unavailable.class, () -> access.mains(0, 0, 1, 1, 0)).reason);
        active.set(false);
        assertFalse(access.sameProvider(access));
        assertEquals(IslandAccess.Reason.EXPIRED,
                assertThrows(IslandAccess.Unavailable.class, () -> access.column(BlockPos.ZERO)).reason);
    }

    @Test void onlyTheOwningMemberAndBindingCanClaimThisFloor() {
        var rows = new ListTag();
        rows.add(row(0, 2, 90));
        rows.add(row(1, 120, 150));
        reply.put("rows", rows);
        var access = open();
        var id = new IslandAccess.Id(-1L, 0, 0);
        var bounds = new IslandAccess.Bounds(-10, 0, -10, 10, 180, 10);
        var main = new IslandAccess.Main(binding, id, "junction", BlockPos.ZERO, bounds, access.anchors().getFirst(), "");
        var floor = access.floor(-2, 90, 1).orElseThrow();
        assertTrue(floor.on(main));
        assertFalse(floor.on(new IslandAccess.Main(new Object(), id, "junction", BlockPos.ZERO, bounds, access.anchors().getFirst(), "")));
        assertFalse(access.floor(-2, 150, 1).orElseThrow().on(main));
        assertTrue(access.floor(-2, 91, 1).isEmpty());
        assertFalse(access.floor(-12, 90, 1).orElseThrow().on(main));
        var layers = access.column(new BlockPos(-2, 90, 1));
        assertEquals(id, RegionalLocator.nearest(layers, 90).orElseThrow().run().id());
        assertEquals(1, RegionalLocator.nearest(layers, 149).orElseThrow().run().id().member());
        assertTrue(RegionalLocator.nearest(layers, 600).isEmpty());
        assertTrue(RegionalLocator.Filter.parse("profile=classic origin=junction water=none").accepts(main));
        assertFalse(RegionalLocator.Filter.parse("origin=joined_water").accepts(main));
        assertThrows(IllegalArgumentException.class, () -> RegionalLocator.Filter.parse("marine=true marine=false"));
        var point = new HashMap<String,Object>();
        var data = new HashMap<String,Object>();
        var survey = new RegionalAtlas(access, 90, data);
        assertEquals(149, survey.sample(-2, 1, point)); // Top occupied block.
        assertEquals(150, access.floor(-2, 150, 1).orElseThrow().feetY());
        assertEquals("island-atlas/2", data.get("format"));
        assertEquals(2, ((Map<?,?>) data.get("members")).size());
        assertEquals(List.of(List.of(id.key(), 2, 90, "SOLID", 64),
                List.of("ffffffffffffffff.1.0", 120, 150, "SOLID", 64)), point.get("runs"));
    }

    @Test void prisonPartitionsAndDeduplicatesWithoutSharingStackedOwnership() {
        var rows = new ListTag();
        var anchor = row(0, 2, 90);
        anchor.putString("source", "junction/a");
        anchor.putString("water", "NONE");
        anchor.putString("origin", "JUNCTION");
        anchor.putIntArray("bounds", new int[]{-20, 0, -20, 20, 180, 20});
        rows.add(anchor);
        reply.put("rows", rows);
        var bridge = new RegionalPrison(open());
        var provider = new MainIslands(2048, 0, bridge, bridge);
        var query = provider.query(-8192, -8, 1, 7);
        var mains = query.read(1);
        assertEquals(1, mains.size());
        assertFalse(query.done());
        assertTrue(query.read(1).isEmpty());
        assertTrue(query.done());
        var main = mains.getFirst();
        assertEquals(-1, main.blockX());
        assertTrue(provider.accepts(main));
        anchor.putString("source", "junction/b");
        assertNotEquals(main.key(), bridge.mains(-2, 1, -2, 1).getFirst().key());
        anchor.putString("origin", "GROUP_SITE");
        anchor.putString("group", "0,0,0");
        // A provider written for the old contract may not grant a return.
        anchor.putBoolean("exitEligible", true);
        assertThrows(IslandAccess.Unavailable.class, () -> bridge.mains(-2, 1, -2, 1));
        anchor.remove("exitEligible");
        anchor.remove("group");
        assertThrows(IslandAccess.Unavailable.class, () -> bridge.mains(-2, 1, -2, 1));
        anchor.putString("group", "0,0,0");
        var closed = bridge.mains(-2, 1, -2, 1).getFirst();
        assertTrue(bridge.current(closed));
        assertFalse(provider.accepts(closed));
        assertTrue(bridge.feet(closed, -2, 1).isEmpty());
        anchor.putString("origin", "JOINED_WATER");
        assertThrows(IslandAccess.Unavailable.class, () -> bridge.mains(-2, 1, -2, 1));
        anchor.putString("water", "MARINE");
        assertFalse(provider.accepts(bridge.mains(-2, 1, -2, 1).getFirst()));
        rows.add(row(1, 120, 150));
        assertEquals(90, bridge.feet(main, -2, 1).orElseThrow());
        var policy = new VisitPolicy(true, 64, 64);
        assertTrue(bridge.visited(main, VisitSweep.sample(policy, null, new VisitSweep.Position(-2, 91, 1))));
        assertFalse(bridge.visited(main, VisitSweep.sample(policy, null, new VisitSweep.Position(-2, 151, 1))));
        // The segment passes through the island, but ends below build height.
        var from = new VisitSweep.Position(-2, 91, 1);
        reply.putString("unavailable", "INVALID_REQUEST");
        assertFalse(bridge.visited(main, VisitSweep.sample(policy, from, new VisitSweep.Position(-2, -129, 1))));
        assertFalse(bridge.visited(main, VisitSweep.sample(policy, null, new VisitSweep.Position(-2, 768, 1))));
        for (int y : new int[]{-128, 767}) {
            var endpoint = new VisitSweep.Position(-2, y, 1);
            assertThrows(IslandAccess.Unavailable.class, () -> bridge.visited(main, VisitSweep.sample(policy, null, endpoint)));
        }
        reply.remove("unavailable");
        anchor.putBoolean("fringe", true);
        assertTrue(bridge.feet(main, -2, 1).isEmpty());
        active.set(false);
        assertFalse(provider.accepts(main));
        assertThrows(IslandAccess.Unavailable.class, () -> provider.query(0,0,1,1).read(1));
    }
}
