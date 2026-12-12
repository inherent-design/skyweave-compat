/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import punchymoves.client.render.ForeignPoseJournal;

/** Classify the original custom callback through Moves' native per-frame component journal. */
public final class NativeItemPose {
    private NativeItemPose() {}

    public static void preserve(Object model, ModelPart arm, Runnable original) {
        ForeignPoseJournal.beginCall(model, List.of(arm));
        boolean completed = false;
        try { original.run(); completed = true; }
        finally { ForeignPoseJournal.endCall(completed); }
    }
}
