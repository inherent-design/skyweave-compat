package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper_neoforge;
import com.seibel.distanthorizons.core.level.IDhLevel;
import design.inherent.skyweavecompat.dh.LevelBinding;
import design.inherent.skyweavecompat.dh.InitializationAdmission;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = ClientLevelWrapper_neoforge.class, remap = false)
abstract class ClientLevelBindingMixin implements LevelBinding {
    @Unique private final InitializationAdmission skyweave$initialization = new InitializationAdmission();
    @Unique private static final AtomicReferenceFieldUpdater<ClientLevelWrapper_neoforge, IDhLevel> skyweave$levelBinding =
            AtomicReferenceFieldUpdater.newUpdater(ClientLevelWrapper_neoforge.class, IDhLevel.class, "dhLevel");

    @Override public boolean skyweave$compareAndSetLevel(Object expected, Object replacement) {
        return skyweave$levelBinding.compareAndSet((ClientLevelWrapper_neoforge)(Object)this,
                (IDhLevel)expected, (IDhLevel)replacement);
    }
    @Override public InitializationAdmission skyweave$initializationAdmission() { return skyweave$initialization; }
}
