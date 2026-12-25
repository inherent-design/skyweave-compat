/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import net.irisshaders.iris.Iris;

/** Only resolved with Iris active. Veil restores the renderer field but the
 * pipeline manager also needs to point at the primary camera on return. */
final class MirrorPrograms {
    private MirrorPrograms() {}

    static void restore() {
        Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
    }
}
