package design.inherent.skyweavefirelands;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Firelands.ID)
public final class Firelands {
    public static final String ID = "skyweave_firelands";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final DeferredBlock<FirelandsPortalBlock> PORTAL = BLOCKS.register("portal", FirelandsPortalBlock::new);

    public Firelands(IEventBus bus) {
        BLOCKS.register(bus);
        var items = DeferredRegister.createItems(ID);
        var igniter = items.register("portal_igniter", Igniter::new);
        items.register(bus);
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
        tabs.register("firelands", () -> CreativeModeTab.builder()
                .title(Component.translatable("item_group.skyweave_firelands.firelands"))
                .icon(igniter::toStack)
                .displayItems((parameters, output) -> output.accept(igniter.get()))
                .withSearchBar().build());
        tabs.register(bus);
    }

    private static final class Igniter extends Item {
        Igniter() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var level = context.getLevel();
            var target = context.getClickedPos().relative(context.getClickedFace());
            if (!level.isEmptyBlock(target)) return InteractionResult.FAIL;
            var frame = FirelandsPortalShape.findEmptyPortalShape(level, target, Direction.Axis.X);
            if (frame.isEmpty()) return InteractionResult.FAIL;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (!frame.get().createPortalBlocks()) return InteractionResult.FAIL;
            context.getItemInHand().consume(1, context.getPlayer());
            return InteractionResult.CONSUME;
        }
    }
}
