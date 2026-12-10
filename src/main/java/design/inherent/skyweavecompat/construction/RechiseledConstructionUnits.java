package design.inherent.skyweavecompat.construction;

import com.supermartijn642.rechiseled.api.chiseling.ChiselingBlockShape;
import com.supermartijn642.rechiseled.api.chiseling.ChiselingEntry;
import com.supermartijn642.rechiseled.api.chiseling.ChiselingRecipeManager;
import com.supermartijn642.rechiseled.api.chiseling.ItemWithWorth;
import com.supermartijn642.rechiseled.api.chiseling.plugin.ChiselingRecipeMutationContext;
import com.supermartijn642.rechiseled.api.chiseling.plugin.ChiselingRecipePlugin;
import com.supermartijn642.rechiseled.api.chiseling.plugin.MutableChiselingRecipe;
import dev.tazer.clutternomore.ClutterNoMore;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Keep Rechiseled's native chooser and conversion math, with CNM's actual units. */
public final class RechiseledConstructionUnits implements ChiselingRecipePlugin {
    private static boolean installed;
    private RechiseledConstructionUnits() {}

    public static void install() {
        if (installed) return;
        ChiselingRecipeManager.registerPlugin(ResourceLocation.fromNamespaceAndPath("skyweave_compat", "construction_units"),
                new RechiseledConstructionUnits(), Integer.MAX_VALUE - 1);
        installed = true;
    }

    @Override public void mutateRecipes(ChiselingRecipeMutationContext context) {
        // CNM resolves concrete groups later, but its selected unit convention is already
        // known. Use the native mutation stage once; its datapack buffer is consumable.
        if (!ClutterNoMore.STARTUP_CONFIG.shapeMaps.value()) return;
        for (MutableChiselingRecipe recipe : context.allRecipes()) {
            List<ChiselingEntry> entries = List.copyOf(recipe.entries());
            boolean changed = false;
            for (ChiselingEntry entry : entries) for (ChiselingBlockShape shape : ChiselingBlockShape.values()) {
                if (entry.hasRegularItem(shape)) changed |= changes(entry, shape, false);
                if (entry.hasConnectingItem(shape)) changed |= changes(entry, shape, true);
            }
            if (!changed) continue;
            // The native mutation API owns the replacement entries. Keep their item/shape
            // order and regular/connecting distinctions; never copy upstream recipe files.
            recipe.clear();
            for (ChiselingEntry entry : entries) {
                var builder = recipe.newEntry();
                for (ChiselingBlockShape shape : ChiselingBlockShape.values()) {
                    if (entry.hasRegularItem(shape)) {
                        var value = entry.getRegularItem(shape);
                        builder.regularItem(shape, value.item(), worth(entry, shape, false));
                    }
                    if (entry.hasConnectingItem(shape)) {
                        var value = entry.getConnectingItem(shape);
                        builder.connectingItem(shape, value.item(), worth(entry, shape, true));
                    }
                }
                builder.submit();
            }
        }
    }

    private static boolean changes(ChiselingEntry entry, ChiselingBlockShape shape, boolean connecting) {
        var value = connecting ? entry.getConnectingItem(shape) : entry.getRegularItem(shape);
        return Float.compare(value.worth(), worth(entry, shape, connecting)) != 0;
    }

    private static float worth(ChiselingEntry entry, ChiselingBlockShape shape, boolean connecting) {
        ItemWithWorth value = connecting ? entry.getConnectingItem(shape) : entry.getRegularItem(shape);
        if (shape == ChiselingBlockShape.BLOCK) return value.worth();
        if (connecting && entry.hasConnectingItem(ChiselingBlockShape.BLOCK))
            return entry.getConnectingItem(ChiselingBlockShape.BLOCK).worth();
        if (entry.hasRegularItem(ChiselingBlockShape.BLOCK))
            return entry.getRegularItem(ChiselingBlockShape.BLOCK).worth();
        // A standalone non-block entry has no established full-block unit to borrow.
        return value.worth();
    }
}
