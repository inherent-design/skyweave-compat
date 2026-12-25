package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.seibel.distanthorizons.core.sql.repo.AbstractDhRepo;
import design.inherent.skyweavecompat.dh.SqlitePaths;
import java.io.File;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Select before native repo publication so every connection and corruption key uses the same URL. */
@Mixin(value = AbstractDhRepo.class, remap = false)
abstract class SqlitePathMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;toString()Ljava/lang/String;"),
            slice = @Slice(from = @At(value = "FIELD",
                    target = "Lcom/seibel/distanthorizons/core/sql/repo/AbstractDhRepo;databaseFile:Ljava/io/File;", opcode = Opcodes.GETFIELD),
                    to = @At(value = "FIELD", target = "Lcom/seibel/distanthorizons/core/sql/repo/AbstractDhRepo;connectionString:Ljava/lang/String;",
                            opcode = Opcodes.PUTFIELD)), require = 1, allow = 1)
    private String skyweave$nativeLongPath(String connection,
            @Local(argsOnly = true) File database) {
        return SqlitePaths.connection(connection, database);
    }
}
