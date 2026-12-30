package design.inherent.skyweavecompat.terrain;

import design.inherent.skyweavecompat.SkyweaveCompat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;

/**
 * Capture on the level thread. A worker may then ask for immutable, natural geometry.
 * Only a complete empty answer rules out a destination. Never move a player on this evidence alone.
 */
public final class IslandAccess {
    public record Id(long cluster, int member, int fragment) {
        public String key() { return Long.toHexString(cluster) + "." + member + "." + fragment; }
    }
    /** Inclusive world coordinates after rotation. */
    public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public Bounds {
            if (minX > maxX || minY > maxY || minZ > maxZ) throw new Unavailable(Reason.PROVIDER_FAILURE);
        }
        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }
    /** One possible or selected combination. Water describes natural terrain, never a routed current. */
    public record Anchor(String profile, String origin, String landscape, String water) {
        public Anchor {
            if (!profile.matches("[a-z0-9_.:/-]{1,128}") || !List.of("JUNCTION", "GROUP_SITE", "JOINED_WATER").contains(origin)
                    || !landscape.matches("[A-Z_]{1,32}") || !water.matches("[A-Z_]{1,32}")
                    || origin.equals("JOINED_WATER") != water.equals("MARINE"))
                throw new Unavailable(Reason.PROVIDER_FAILURE);
        }
        static Anchor from(Object row) {
            if (row instanceof Map<?,?> data && data.get("profile") instanceof String profile
                    && data.get("origin") instanceof String origin && data.get("landscape") instanceof String landscape
                    && data.get("water") instanceof String water)
                return new Anchor(profile, origin, landscape, water);
            throw new Unavailable(Reason.PROVIDER_FAILURE);
        }
    }
    /** Save source and id with the world's generation identity. The binding is never persistent. */
    public record Main(Object binding, Id id, String source, BlockPos center, Bounds bounds, Anchor selected, String group) {
        public Main { checkOrigin(selected.origin(), group); }
        public String profile() { return selected.profile(); }
        public String origin() { return selected.origin(); }
        public boolean marine() { return origin().equals("JOINED_WATER"); }
    }
    private static void checkOrigin(String origin, String group) {
        boolean valid = switch (origin) {
            case "JUNCTION" -> group.isEmpty();
            case "GROUP_SITE", "JOINED_WATER" -> !group.isBlank();
            default -> false;
        };
        if (!valid) throw new Unavailable(Reason.PROVIDER_FAILURE);
    }
    /** The parent before loose fringe or cell offsets. Use the actual run for support. */
    public record Place(String source, String origin, String group, String pattern, BlockPos parent, Bounds bounds,
                        String landscape, String water) {
        public Place { checkOrigin(origin, group); }
    }
    public record Run(Id id, boolean fringe, int min, int end, String material) {
        public boolean contains(int y) { return y >= min && y < end; }
    }
    public record Guide(int low, int high, int gold, int iron, boolean platinum) {}
    public record Layer(Run run, String profile, String role, BlockPos center, int reference, int depth,
            Optional<Guide> guide, Place place) {}
    public record Floor(Object binding, int x, int z, Run support) {
        public int feetY() { return support.end(); }
        public boolean on(Main main) {
            return binding == main.binding() && main.bounds().contains(x, feetY() - 1, z)
                    && !support.fringe() && support.id().cluster() == main.id().cluster()
                    && support.id().member() == main.id().member();
        }
    }
    public enum Reason { INVALID_REQUEST, EXPIRED, BUDGET, UNSUPPORTED, PROVIDER_FAILURE }
    public static final class Unavailable extends RuntimeException {
        public final Reason reason;
        private Unavailable(Reason reason) {
            super("Island survey unavailable (" + reason + ")");
            this.reason = reason;
        }
    }

    private static volatile Function<ChunkGenerator,Map<String,?>> provider;
    private final Object binding;
    private final int minY, maxY;
    private final Map<String,String> families;
    private final List<Anchor> anchors;
    private final BooleanSupplier active;
    private final Predicate<RandomSpreadStructurePlacement> regionalSpread;
    private final BiFunction<BoundingBox,Integer,CompoundTag> mains;
    private final BiFunction<Integer,Integer,CompoundTag> floors;
    private final Function<BlockPos,CompoundTag> column, mining;

    public static void register(IEventBus bus) { bus.addListener(IslandAccess::receive); }

    @SuppressWarnings("unchecked")
    private static void receive(InterModProcessEvent event) {
        InterModComms.getMessages(SkyweaveCompat.ID, "skyweave:island_survey_v4"::equals)
                .filter(message -> message.senderModId().equals("skyweave"))
                .forEach(message -> {
                    if (provider != null || !(message.messageSupplier().get() instanceof Function<?,?> open))
                        throw new IllegalStateException("Expected one Skyweave island survey provider");
                    provider = (Function<ChunkGenerator,Map<String,?>>) open;
                });
    }

    public static IslandAccess open(ServerLevel level) {
        if (!level.getServer().isSameThread()) throw new Unavailable(Reason.INVALID_REQUEST);
        var open = provider;
        if (open == null || !RegionalWorld.owns(level) || !RegionalWorld.matches(level))
            throw new Unavailable(Reason.UNSUPPORTED);
        return new IslandAccess(open.apply(level.getChunkSource().getGenerator()));
    }

    @SuppressWarnings("unchecked")
    IslandAccess(Map<String,?> operations) {
        if (!(operations.get("anchors") instanceof List<?> rows) || rows.isEmpty() || rows.size() > 132)
            throw new Unavailable(Reason.PROVIDER_FAILURE);
        anchors = rows.stream().map(Anchor::from).distinct().toList();
        families = Map.copyOf((Map<String,String>) operations.get("families"));
        regionalSpread = operations.get("regionalSpread") instanceof Predicate<?> grid
                ? (Predicate<RandomSpreadStructurePlacement>) grid : placement -> false;
        minY = (int) operations.get("minY");
        maxY = (int) operations.get("maxY");
        if (minY >= maxY) throw new Unavailable(Reason.PROVIDER_FAILURE);
        binding = Objects.requireNonNull(operations.get("binding"));
        active = (BooleanSupplier) Objects.requireNonNull(operations.get("active"));
        mains = (BiFunction<BoundingBox,Integer,CompoundTag>) Objects.requireNonNull(operations.get("mains"));
        floors = (BiFunction<Integer,Integer,CompoundTag>) Objects.requireNonNull(operations.get("floors"));
        mining = (Function<BlockPos,CompoundTag>) Objects.requireNonNull(operations.get("mining"));
        column = (Function<BlockPos,CompoundTag>) Objects.requireNonNull(operations.get("column"));
        requireActive();
    }

    /** Registry IDs selected by this world's generator after the replacement switches resolve. */
    public List<Anchor> anchors() { requireActive(); return anchors; }

    public Map<String,String> families() { requireActive(); return families; }

    /** Without an explicit placement guarantee a custom grid gives partial search coverage. */
    public boolean ownsSpread(RandomSpreadStructurePlacement placement) {
        requireActive();
        return regionalSpread.test(Objects.requireNonNull(placement));
    }

    public boolean active() { return active.getAsBoolean(); }
    public boolean owns(Main main) { return active() && binding == main.binding(); }
    public boolean sameProvider(IslandAccess other) { return other != null && binding == other.binding && active(); }
    private void requireActive() { if (!active()) throw new Unavailable(Reason.EXPIRED); }

    public List<Main> mains(int minX, int minZ, int maxX, int maxZ, int capacity) {
        requireActive();
        if (minX > maxX || minZ > maxZ || capacity < 0) throw new Unavailable(Reason.INVALID_REQUEST);
        return decode(mains.apply(new BoundingBox(minX, 0, minZ, maxX, 0, maxZ), capacity), row -> {
            var id = id(row);
            var box = row.getIntArray("bounds");
            if (box.length != 6 || id.member() != 0 || id.fragment() != 0 || row.contains("exitEligible")) throw new Unavailable(Reason.PROVIDER_FAILURE);
            var selected = new Anchor(text(row, "profile"), text(row, "origin"), text(row, "landscape"), text(row, "water"));
            if (!anchors.contains(selected)) throw new Unavailable(Reason.PROVIDER_FAILURE);
            return new Main(binding, id, text(row, "source"), center(row),
                    new Bounds(box[0], box[1], box[2], box[3], box[4], box[5]), selected,
                    row.contains("group") ? text(row, "group") : "");
        });
    }

    /** The provider accepts block heights in this half-open range. */
    public boolean containsHeight(int y) { return y >= minY && y < maxY; }

    public List<Layer> column(BlockPos at) {
        requireActive();
        return decode(column.apply(at.immutable()), IslandAccess::layer);
    }

    public List<Layer> mining(BlockPos at) {
        requireActive();
        return decode(mining.apply(at.immutable()), IslandAccess::layer);
    }

    private static Layer layer(CompoundTag row) {
        Optional<Guide> guide = Optional.empty();
        if (row.contains("targets")) {
            var t = row.getIntArray("targets");
            if (t.length != 4 || t[0] > t[1]) throw new Unavailable(Reason.PROVIDER_FAILURE);
            guide = Optional.of(new Guide(t[0], t[1], t[2], t[3], flag(row, "platinum")));
        }
        var box = row.getIntArray("bounds");
        var parent = row.getIntArray("parent");
        if (box.length != 6 || parent.length != 3) throw new Unavailable(Reason.PROVIDER_FAILURE);
        var place = new Place(text(row, "source"), text(row, "origin"), row.contains("group") ? text(row, "group") : "",
                text(row, "pattern"), new BlockPos(parent[0], parent[1], parent[2]),
                new Bounds(box[0], box[1], box[2], box[3], box[4], box[5]), text(row, "landscape"), text(row, "water"));
        return new Layer(run(row), text(row, "profile"), text(row, "role"), center(row),
                number(row, "reference"), number(row, "depth"), guide, place);
    }

    public List<Floor> floors(int x, int z) {
        requireActive();
        return decode(floors.apply(x, z), row -> {
            var support = run(row);
            if (!support.material().equals("SOLID")) throw new Unavailable(Reason.PROVIDER_FAILURE);
            return new Floor(binding, x, z, support);
        });
    }

    public Optional<Floor> floor(int x, int feetY, int z) {
        if (!containsHeight(feetY)) throw new Unavailable(Reason.INVALID_REQUEST);
        return floors(x, z).stream().filter(f -> f.feetY() == feetY).findFirst();
    }

    private <T> List<T> decode(CompoundTag reply, Function<CompoundTag,T> read) {
        requireActive();
        if (reply.contains("unavailable")) throw new Unavailable(Reason.valueOf(reply.getString("unavailable")));
        if (!(reply.get("rows") instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)
            throw new Unavailable(Reason.PROVIDER_FAILURE);
        var result = list.stream().map(row -> read.apply((CompoundTag) row)).toList();
        requireActive();
        return result;
    }

    private static Id id(CompoundTag tag) {
        if (!tag.contains("cluster", Tag.TAG_LONG)) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return new Id(tag.getLong("cluster"), number(tag, "member"), number(tag, "fragment"));
    }
    private static Run run(CompoundTag tag) {
        int min = number(tag, "min"), end = number(tag, "end");
        if (min >= end) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return new Run(id(tag), flag(tag, "fringe"), min, end, text(tag, "material"));
    }
    private static int number(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_INT)) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return tag.getInt(key);
    }
    private static boolean flag(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_BYTE)) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return tag.getBoolean(key);
    }
    private static String text(CompoundTag tag, String key) {
        String value = tag.getString(key);
        if (value.isBlank()) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return value;
    }
    private static BlockPos center(CompoundTag tag) {
        var pos = tag.getIntArray("center");
        if (pos.length != 3) throw new Unavailable(Reason.PROVIDER_FAILURE);
        return new BlockPos(pos[0], pos[1], pos[2]);
    }
}
