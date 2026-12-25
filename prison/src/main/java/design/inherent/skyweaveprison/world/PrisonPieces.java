/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Point;

/** Preview only. Full shell envelopes in world blocks, even when only a slice is visible. */
public final class PrisonPieces {
    private PrisonPieces() {}
    public static final int VERSION = 1;

    public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        static Bounds between(Point a, Point b, int offset) {
            return new Bounds(Math.min(a.x(), b.x()), a.y() + offset, Math.min(a.z(), b.z()),
                    Math.max(a.x(), b.x()) + 1, b.y() + offset + 1, Math.max(a.z(), b.z()) + 1);
        }
    }

    public record Piece(String id, String parentId, String kind, String family, String label,
                        Point anchor, Bounds bounds, Point door, int turns, boolean mirrored,
                        List<String> controls) {
        public Piece { controls = List.copyOf(controls); }
    }

    private static final List<String> COURT = List.of("reference_percent", "monumental_percent", "lamp_interval");

    /** Use exactly the effective seed passed to CourtNetwork, including the profile salt. */
    public static List<Piece> describe(CourtNetwork.District district, long seed, CourtPolicy policy,
                                       int offset, int districtX, int districtZ) {
        if ((policy.version() < 8 || policy.version() > 17) || offset != 32)
            throw new IllegalArgumentException("Expected court construction 8–17 at offset 32");
        int x = Math.multiplyExact(districtX, 256), z = Math.multiplyExact(districtZ, 256);
        var pieces = new ArrayList<Piece>();
        for (var socket : district.complexes()) {
            var main = socket.main();
            var key = main.key();
            String parent = "main/" + key.cellX() + "/" + key.cellZ() + "/" + key.seed();
            var anchor = new Point(main.blockX(), socket.exitY(), main.blockZ());
            int r = socket.radius();
            // Use the same local frame as room doors. Depth zero is the room facade.
            var frame = new HousingSurvey.Wing("", socket, 1, 0);
            int origin = -r - socket.doorDepth();
            var court = Bounds.between(frame.point(origin-r, -1, -r),
                    frame.point(origin+r, socket.shoulder()-2, r), offset);
            var controls = new ArrayList<>(COURT);
            if (socket.shape() != null) {
                if (socket.shape().courtHeight() != 0) controls.removeAll(List.of("reference_percent", "monumental_percent"));
                controls.addAll(List.of("shape.court_height", "shape.void_layers", "shape.secondary_courts"));
            }
            pieces.add(new Piece(parent+"/court", parent, "court", "primary", "Courtyard",
                    anchor, court, null, socket.turns(), false, controls));
            if(socket.shoulder()<socket.height()) {
                var shaft=new Bounds(anchor.x()-96,offset+16+socket.shoulder(),anchor.z()-96,
                        anchor.x()+97,offset+16+socket.height(),anchor.z()+97);
                pieces.add(new Piece(parent+"/court/abyss",parent+"/court","court","abyss","Upper abyss",
                        anchor,shaft,null,socket.turns(),false,controls));
            }
            for (int i = 0; i < socket.annexes(); i++) {
                int side = i == 0 ? -1 : 1;
                int center = origin + side * (r + 10), rear = Math.max(32, r + 4);
                var annex = Bounds.between(frame.point(center-16, 5, rear+5),
                        frame.point(center+16, 31, rear+37), offset);
                pieces.add(new Piece(parent+"/annex/"+side, parent, "court", "annex", "Secondary courtyard",
                        anchor, annex, null, socket.turns(), false, List.of("shape.secondary_courts", "shape.court_height")));
            }
            // Repeat only the small deterministic room list used by the command directory.
            // Never re-plan the district, read a world, or walk the material columns.
            for (var room : socket.program(seed, policy.rooms().orElseThrow())) {
                var f = room.family();
                var wing = new HousingSurvey.Wing("", socket, room.side(), room.floor());
                int center = room.center(), half = f.width / 2;
                var bounds = Bounds.between(wing.point(0, -1, center-half),
                        wing.point(f.depth-1, f.height-2, center+half), offset);
                var p = wing.point(0, 0, center);
                var door = new Point(p.x(), p.y()+offset, p.z());
                String family = f.name().toLowerCase(Locale.ROOT);
                String id = parent+"/room/"+room.side()+"/"+room.floor()+"/"+center+"/"+family;
                var fields = new ArrayList<String>();
                if (socket.shape() != null) fields.addAll(List.of("shape.room_count", "shape.wings",
                        "shape.levels", "shape.separation", "shape.width", "shape.court_height"));
                if (policy.version() >= 10) fields.addAll(List.of("shape.dressing.detail_percent",
                        "shape.dressing.furniture_percent", "shape.dressing.variant", "shape.dressing.detail_blocks",
                        "shape.dressing.extra_fittings", "shape.dressing.lamps"));
                if (WingRoutes.housing(f)) fields.addAll(List.of("rooms.communal_percent",
                        "rooms.controlled_percent", "rooms.third_wing_percent", "rooms.cell_cache_interval"));
                else if (f == CourtRooms.Family.EXECUTION) fields.add("rooms.execution_percent");
                pieces.add(new Piece(id, parent, "room", family, RoomDirectory.label(f),
                        anchor, bounds, door, socket.turns(), room.side() < 0, fields));
            }
        }
        return pieces.stream().filter(piece -> {
            var b = piece.bounds();
            return b.minX() < x+256 && b.maxX() > x && b.minZ() < z+256 && b.maxZ() > z;
        }).toList();
    }
}
