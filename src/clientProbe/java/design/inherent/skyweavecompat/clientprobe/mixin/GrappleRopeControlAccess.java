/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController;
import com.yyon.grapplinghook.util.Vec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=GrapplingHookPhysicsController.class,remap=false)
public interface GrappleRopeControlAccess {
    @Accessor("motion") Vec skyweave$ropeMotion();
    @Accessor("playerMovement") Vec skyweave$ropeMovement();
    @Accessor("playerForward") double skyweave$ropeForward();
    @Accessor("playerStrafe") double skyweave$ropeStrafe();
}
