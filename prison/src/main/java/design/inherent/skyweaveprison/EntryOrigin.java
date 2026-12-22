package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.state.PrisonData;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One operator return per stay. Stored with the player's dimension, separately from earned progress. */
record EntryOrigin(UUID world, UUID player, UUID entry, ResourceKey<Level> dimension, Vec3 point, float yaw, float pitch) {
    private static final String KEY = "skyweave_prison:operator_return";

    static EntryOrigin capture(ServerPlayer player, UUID entry) {
        var data = PrisonData.get(player.server);
        return new EntryOrigin(data.ledger().world(),player.getUUID(),entry,player.level().dimension(),
                player.position(),player.getYRot(),player.getXRot());
    }

    CompoundTag encode() {
        var tag = new CompoundTag();
        tag.putUUID("world",world);
        tag.putUUID("player",player);
        tag.putUUID("entry",entry);
        tag.putString("dimension",dimension.location().toString());
        tag.putDouble("x",point.x);
        tag.putDouble("y",point.y);
        tag.putDouble("z",point.z);
        tag.putFloat("yaw",yaw);
        tag.putFloat("pitch",pitch);
        return tag;
    }

    static EntryOrigin decode(CompoundTag tag, UUID world, UUID player) {
        if (!tag.hasUUID("world") || !tag.hasUUID("player") || !tag.hasUUID("entry")
                || !world.equals(tag.getUUID("world")) || !player.equals(tag.getUUID("player"))
                || !tag.contains("x",Tag.TAG_DOUBLE) || !tag.contains("y",Tag.TAG_DOUBLE)
                || !tag.contains("z",Tag.TAG_DOUBLE) || !tag.contains("yaw",Tag.TAG_FLOAT)
                || !tag.contains("pitch",Tag.TAG_FLOAT)) return null;
        var id = ResourceLocation.tryParse(tag.getString("dimension"));
        var point = new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
        float yaw = tag.getFloat("yaw"), pitch = tag.getFloat("pitch");
        if (id == null
                || !Double.isFinite(point.x + point.y + point.z)
                || Math.abs(point.x)>30000000 || Math.abs(point.z)>30000000 || Math.abs(point.y)>20000000
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return null;
        return new EntryOrigin(world,player,tag.getUUID("entry"),ResourceKey.create(Registries.DIMENSION,id),point,yaw,pitch);
    }

    static EntryOrigin read(ServerPlayer player) {
        if (!player.level().dimension().equals(PrisonContent.DIMENSION)) return null;
        var origin = decode(player.getPersistentData().getCompound(KEY),PrisonData.get(player.server).ledger().world(),player.getUUID());
        return origin != null && !origin.dimension.equals(PrisonContent.DIMENSION) ? origin : null;
    }

    void commit(ServerPlayer owner) {
        PrisonData.get(owner.server).changed();
        owner.getPersistentData().put(KEY,encode());
    }

    static void clear(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
    }

    static void respawn(ServerPlayer old, ServerPlayer next) {
        if (next.level().dimension().equals(PrisonContent.DIMENSION) && old.getUUID().equals(next.getUUID())) {
            var origin = read(old);
            if (origin != null) origin.commit(next);
        } else clear(next);
    }
}
