package design.inherent.skyweavecompat.client.fwa;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.block.model.BakedQuad;

/**
 * Separates an admitted native cauldron model's vessel prefix from its resolved surface.
 * The caller supplies the same native query seed, state, side, model data, and render layer.
 * Identity/order disagreement refuses the snapshot instead of guessing from sprite names.
 */
public record CauldronParts(List<BakedQuad> vessel, List<BakedQuad> surface) {
    public CauldronParts {
        vessel = List.copyOf(vessel);
        surface = List.copyOf(surface);
    }

    public static Optional<CauldronParts> split(List<BakedQuad> resolved, List<BakedQuad> vesselPrefix) {
        if (resolved == null || vesselPrefix == null || resolved.size() < vesselPrefix.size())
            return Optional.empty();
        for (int i = 0; i < resolved.size(); i++) {
            BakedQuad quad = resolved.get(i);
            if (quad == null || i < vesselPrefix.size() && quad != vesselPrefix.get(i))
                return Optional.empty();
        }
        return Optional.of(new CauldronParts(
                resolved.subList(0, vesselPrefix.size()),
                resolved.subList(vesselPrefix.size(), resolved.size())));
    }
}
