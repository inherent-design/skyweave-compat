package design.inherent.skyweavecompat.prison;

import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonHooks;

/** Metadata selection precedes each call; a disabled unit never resolves the foreign API. */
public final class PrisonMachinery {
    private PrisonMachinery() {}
    public static void create() { CreateGuard.register(); }
    public static void sable() { SableGuard.register(); }
    private static final class CreateGuard {
        static void register() {
            PrisonHooks.protectedProviders.add("create");
        }
    }
    private static final class SableGuard {
        static void register() {
            PrisonHooks.fixedTerrain=(level,pos)->{
                try {
                    var container=dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
                    return container!=null&&!container.inBounds(pos)&&dev.ryanhcode.sable.Sable.HELPER.getContaining(level,pos)==null;
                }catch(LinkageError unavailable){return false;}
            };
            PrisonHooks.protectedProviders.add("sable");
        }
    }
}
