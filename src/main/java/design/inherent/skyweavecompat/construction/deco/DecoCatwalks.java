package design.inherent.skyweavecompat.construction.deco;

import com.github.talrey.createdeco.BlockRegistry;
import com.github.talrey.createdeco.api.Catwalks;
import com.github.talrey.createdeco.api.Supports;
import com.github.talrey.createdeco.api.Wedges;
import com.github.talrey.createdeco.blocks.CatwalkRailingBlock;
import com.github.talrey.createdeco.connected.SpriteShifts;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.BlockEntry;
import design.inherent.skyweavecompat.SkyweaveCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Native Deco factories, two new material keys, and DnD sprites; no copied block implementation. */
public final class DecoCatwalks {
    private record Railing(String material, BlockEntry<CatwalkRailingBlock> block) {}
    private static final List<Railing> RAILINGS = new ArrayList<>();
    private DecoCatwalks() {}

    public static void register(IEventBus bus) {
        var registrate = CreateRegistrate.create(SkyweaveCompat.ID);
        registrate.defaultCreativeTab(CreativeModeTabs.BUILDING_BLOCKS);
        for (String material : List.of("Gold", "Netherite")) {
            String key = material.toLowerCase(Locale.ROOT);
            var shift = CTSpriteShifter.getCT(AllCTTypes.OMNIDIRECTIONAL,
                    ResourceLocation.fromNamespaceAndPath("dndecor", "block/catwalks/" + key + "_catwalk"),
                    ResourceLocation.fromNamespaceAndPath("dndecor", "block/catwalks/" + key + "_catwalk_connected"));
            if (SpriteShifts.CATWALK_TOPS.putIfAbsent(material, shift) != null)
                throw new IllegalStateException("Deco already owns the new catwalk material: " + material);
            Catwalks.build(registrate, material).register();
            var railing = Catwalks.buildRailing(registrate, material).register();
            RAILINGS.add(new Railing(material, railing));
            Catwalks.buildStair(registrate, material).register();
            Supports.build(registrate, material).register();
            Wedges.build(registrate, material).register();
        }
        registrate.registerEventListeners(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            // All providers finish native registration first; retain every native map entry.
            for (var railing : RAILINGS)
                if (BlockRegistry.CATWALK_RAILINGS.putIfAbsent(railing.material, railing.block) != null)
                    throw new IllegalStateException("Deco already owns the new railing material: " + railing.material);
        }));
    }
}
