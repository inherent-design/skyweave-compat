package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.construction.CatwalkSaveIdentity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.loading.FMLPaths;

/** One closed native flat chunk with bridge and legacy identities, plus stored item components. */
final class CatwalkWorldProbe {
    static final String EXPECTED = "catwalk-world-expected.nbt";
    private static final BlockPos CHEST = new BlockPos(1, 80, 12);
    static void run(MinecraftServer server, boolean write, JsonObject report) throws Exception {
        var level = server.overworld(); var root = FMLPaths.GAMEDIR.get();
        var path = root.resolve(EXPECTED); CompoundTag expected;
        if (write) {
            expected = new CompoundTag(); expected.putLong("writerPid", ProcessHandle.current().pid());
            var entries = new ListTag();
            level.setBlockAndUpdate(CHEST, Blocks.CHEST.defaultBlockState());
            var chest = (ChestBlockEntity) level.getBlockEntity(CHEST);
            int index = 0;
            var ids = new java.util.ArrayList<>(CatwalkSaveIdentity.BLOCKS);
            for (var metal : java.util.List.of("andesite", "brass", "copper", "industrial", "iron", "zinc", "gold", "netherite")) ids.add("dndecor:" + metal + "_catwalk");
            for (var id : ids) {
                var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
                check(block != Blocks.AIR, "Missing writer identity " + id);
                var pos = new BlockPos(1 + index % 9, 80, 8 + index / 9);
                var state = block.defaultBlockState();
                if (state.hasProperty(BlockStateProperties.WATERLOGGED)) state = state.setValue(BlockStateProperties.WATERLOGGED, true);
                var layer = block.getStateDefinition().getProperty("layer");
                if (layer != null) state = state.setValue((net.minecraft.world.level.block.state.properties.IntegerProperty) layer, 8);
                level.setBlockAndUpdate(pos, state);
                check(level.getBlockState(pos).equals(state), "Writer lost placed state " + id);
                var item = new ItemStack(block, 3); item.set(DataComponents.CUSTOM_NAME, Component.literal("Retained " + id));
                chest.setItem(index, item);
                var entry = new CompoundTag(); entry.putLong("pos", pos.asLong()); entry.put("state", NbtUtils.writeBlockState(state));
                entry.put("item", item.save(level.registryAccess())); entries.add(entry); index++;
            }
            chest.setChanged(); expected.put("entries", entries); expected.putString("generator", level.getChunkSource().getGenerator().getClass().getName());
            check(expected.getString("generator").equals("net.minecraft.world.level.levelgen.FlatLevelSource"), "Only owned flat worlds may be captured");
            NbtIo.writeCompressed(expected, path);
        } else {
            expected = NbtIo.readCompressed(path, NbtAccounter.create(262144));
            check(expected.getLong("writerPid") != ProcessHandle.current().pid(), "Reader must be a fresh native process");
            var entries = expected.getList("entries", Tag.TAG_COMPOUND);
            check(entries.size() == 18, "Exact bridge/legacy catalogue required");
            check(level.getBlockEntity(CHEST) instanceof ChestBlockEntity, "Native reader lost saved inventory");
            var chest = (ChestBlockEntity) level.getBlockEntity(CHEST);
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.getCompound(i); var pos = BlockPos.of(entry.getLong("pos"));
                check(level.getBlockState(pos).equals(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry.getCompound("state"))), "Disk reader changed block identity/state at " + pos);
                var item = ItemStack.parse(level.registryAccess(), entry.getCompound("item")).orElseThrow();
                check(ItemStack.matches(item, chest.getItem(i)), "Disk reader changed stored identity/count/components at " + i);
            }
        }
        report.addProperty("worldWriter", write); report.addProperty("writerPid", expected.getLong("writerPid"));
        report.addProperty("worldBlocks", 18); report.addProperty("storedItems", 18); report.addProperty("generator", expected.getString("generator"));
        report.addProperty("worldPassed", true);
    }
    private static void check(boolean pass, String message) { if (!pass) throw new IllegalStateException(message); }
}
