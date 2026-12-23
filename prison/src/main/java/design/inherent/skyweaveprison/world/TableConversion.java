/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

/** One use of an original table. No prefix grants access while a provider
 * is writing. Ordinary removal outside the provider call always revokes. */
enum TableConversion {
    ORIGINAL, REMOVED, DIRECT, REBUILT, FOREIGN, REJECTED;

    enum Block { VANILLA, AIR, PROVIDER, OTHER }

    /** Stop at the nearest native interaction. A nested event cannot use
     * a provider frame from its caller, and a later placed block has no
     * active right-click dispatch at all. */
    static boolean providerDispatch(java.util.Iterator<StackTraceElement> path) {
        boolean provider=false;
        while (path.hasNext()) {
            var frame=path.next();
            if (frame.getClassName().equals("net.neoforged.neoforge.common.CommonHooks")
                    && frame.getMethodName().equals("onRightClickBlock")) return provider;
            if (frame.getClassName().startsWith("fuzs.visualworkbench.")) provider=true;
        }
        return false;
    }

    TableConversion write(Block from, Block to, boolean nativeWriter) {
        if (!nativeWriter) return FOREIGN;
        if (this == ORIGINAL && from == Block.VANILLA) {
            if (to == Block.PROVIDER) return DIRECT;
            if (to == Block.AIR) return REMOVED;
        }
        if (this == REMOVED && from == Block.AIR && to == Block.PROVIDER) return REBUILT;
        return REJECTED;
    }

    boolean pending() {
        return this == REMOVED || this == DIRECT || this == REBUILT;
    }

    boolean complete(boolean consumed, boolean originalClaim, boolean validGrid) {
        return (this == DIRECT || this == REBUILT) && consumed && originalClaim && validGrid;
    }
}
