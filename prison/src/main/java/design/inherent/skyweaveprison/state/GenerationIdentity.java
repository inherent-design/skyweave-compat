package design.inherent.skyweaveprison.state;

import design.inherent.skyweaveprison.PrisonContent;
import java.io.IOException;
import java.nio.file.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

/** A synchronous first-write marker precedes prison generation, independent of later save scheduling. */
public final class GenerationIdentity {
    private GenerationIdentity() {}
    public static void verify(ServerLevel level,String hash) {
        try {
            var path=level.getServer().getWorldPath(LevelResource.ROOT).toRealPath();
            for(var segment:new String[]{"dimensions",PrisonContent.ID,"labyrinth"}) {
                path=path.resolve(segment);
                if(Files.exists(path,LinkOption.NOFOLLOW_LINKS)) {
                    if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))throw new IOException("Prison storage must be a regular directory: "+path);
                } else Files.createDirectory(path);
            }
            verifyDirectory(path,hash);
        } catch(IOException error) {throw new IllegalStateException("Cannot verify the prison generation profile: "+error.getMessage()+". Restore its recorded profile before opening this world.",error);}
    }
    static void verifyDirectory(Path directory,String hash) throws IOException {
        if(!hash.matches("[a-f0-9]{64}"))throw new IOException("Invalid generation profile hash");
        var marker=directory.resolve("skyweave-prison-profile.sha256");
        if(!Files.exists(marker,LinkOption.NOFOLLOW_LINKS)) {
            var regions=directory.resolve("region");
            if(Files.exists(regions,LinkOption.NOFOLLOW_LINKS)) {
                if(!Files.isDirectory(regions,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid prison region directory");
                try(var files=Files.newDirectoryStream(regions,"*.mca")) {
                    if(files.iterator().hasNext())throw new IOException("Existing prison terrain has no generation marker; automatic conversion is unsupported");
                }
            }
            Files.writeString(marker,hash+"\n",StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        }
        if(!Files.isRegularFile(marker,LinkOption.NOFOLLOW_LINKS)||Files.size(marker)!=65||!Files.readString(marker).equals(hash+"\n"))
            throw new IOException("Prison profile differs from its saved marker "+marker+"; no terrain was converted");
    }
}
