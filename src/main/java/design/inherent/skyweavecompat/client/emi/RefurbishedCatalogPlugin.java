/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.emi;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;

/** Discovery follows the same synced item policy as use; recipes remain pack data. */
@EmiEntrypoint
public final class RefurbishedCatalogPlugin implements EmiPlugin {
    @Override public void register(EmiRegistry registry) {
        if (OptionalIntegrations.enabled(Feature.REFURBISHED_CONTENT_POLICY) || OptionalIntegrations.enabled(Feature.DND_DECO_CATWALKS))
            registry.removeEmiStacks(stack -> RefurbishedContentPolicy.disabled(stack.getItemStack()));
    }
}
