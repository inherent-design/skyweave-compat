package design.inherent.wayfinder;

import java.util.List;

/** Limits apply per request. Neither a policy nor a client packet can grant permission. */
public record TravelPolicy(int cooldownTicks, int placementLookupHeight, int stepsPerTick,
                           int concurrentRequests, int requestTimeoutTicks, List<String> blockedBlocks) {
    public static final TravelPolicy DEFAULT = new TravelPolicy(0, 16, 256, 4, 200, List.of(
            "minecraft:water", "minecraft:lava", "minecraft:bubble_column", "minecraft:fire", "minecraft:soul_fire",
            "minecraft:magma_block", "minecraft:cactus", "minecraft:sweet_berry_bush", "minecraft:wither_rose",
            "minecraft:powder_snow", "minecraft:campfire", "minecraft:soul_campfire", "minecraft:pointed_dripstone",
            "minecraft:cobweb", "minecraft:nether_portal", "minecraft:end_portal", "minecraft:end_gateway"));

    public TravelPolicy {
        blockedBlocks = List.copyOf(blockedBlocks);
        if (cooldownTicks < 0 || cooldownTicks > 12000 || placementLookupHeight < 0 || placementLookupHeight > 64
                || stepsPerTick < 16 || stepsPerTick > 2048 || concurrentRequests < 1 || concurrentRequests > 8
                || requestTimeoutTicks < 20 || requestTimeoutTicks > 1200 || blockedBlocks.size() > 256
                || blockedBlocks.stream().distinct().count() != blockedBlocks.size()
                || blockedBlocks.stream().anyMatch(id -> id.length() > 256 || !id.matches("#?[a-z0-9_.-]+:[a-z0-9_./-]+")))
            throw new IllegalArgumentException("Invalid Wayfinder travel policy");
    }
}
