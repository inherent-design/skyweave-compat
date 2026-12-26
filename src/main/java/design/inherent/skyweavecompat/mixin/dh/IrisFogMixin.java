package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogDrawMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.core.config.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Iris 1.8.14 beta writes FOG_ENABLED every frame even without a shader. */
@Mixin(targets = "net.irisshaders.iris.compat.dh.LodRendererEvents$2", remap = false)
abstract class IrisFogMixin {
    @Redirect(method = "beforeRender", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/api/interfaces/config/IDhApiConfigValue;setValue(Ljava/lang/Object;)Z"),
            require = 1, allow = 1)
    private boolean skyweave$shaderFog(IDhApiConfigValue<EDhApiFogDrawMode> setting, Object requested) {
        var fog = Config.Client.Advanced.Graphics.Fog.enableDhFog;
        String owner = "Skyweave Compat (Iris fog)";
        // DH retains the last caller even after clearing. A null value is already released.
        boolean active = fog.getApiValue() != null;
        if (active && !owner.equals(fog.getApiUser())) return false;
        if (requested == EDhApiFogDrawMode.FOG_DISABLED)
            return setting.setValue(EDhApiFogDrawMode.FOG_DISABLED, owner);
        return active && setting.clearValue();
    }
}
