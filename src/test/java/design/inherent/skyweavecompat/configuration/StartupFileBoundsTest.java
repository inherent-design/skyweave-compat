package design.inherent.skyweavecompat.configuration;

import com.google.gson.Gson;
import design.inherent.skyweavecompat.FeatureSettings;
import design.inherent.skyweavecompat.bootstrap.StartupInput;
import design.inherent.skyweavecompat.terrain.structure.SearchSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class StartupFileBoundsTest {
    @TempDir Path directory;

    @Test void earlyReaderRefusesMalformedUtf8WithoutChangingTheOriginal() throws Exception {
        var path=directory.resolve(FeatureSettings.FILE);
        byte[] invalid={(byte)0xc3,(byte)0x28};
        Files.write(path,invalid);
        assertThrows(IOException.class,()->StartupInput.readFile(path));
        assertThrows(IOException.class,()->new ConfigFile(directory,FeatureSettings.FILE).read());
        assertArrayEquals(invalid,Files.readAllBytes(path));
    }

    @Test void earlyReaderDoesNotSeedMissingPathsOrFollowSymbolicLinks() throws Exception {
        var missing=directory.resolve("missing").resolve(FeatureSettings.FILE);
        assertThrows(IOException.class,()->StartupInput.readFile(missing));
        assertFalse(Files.exists(missing.getParent()));
        var path=directory.resolve(FeatureSettings.FILE);
        String source="# retained comments\r\nnavigation.wayfinder=false\r\n";
        Files.writeString(path,source);
        assertEquals(source,StartupInput.readFile(path));
        var fileLink=directory.resolve("linked.properties");Files.createSymbolicLink(fileLink,path);
        assertThrows(IOException.class,()->StartupInput.readFile(fileLink));
        var directoryLink=directory.resolve("linked-directory");Files.createSymbolicLink(directoryLink,directory);
        assertThrows(IOException.class,()->StartupInput.readFile(directoryLink.resolve(FeatureSettings.FILE)));
        assertEquals(source,Files.readString(path));
    }

    @Test void oversizedValidStartupJsonIsRefusedWithoutRewritingTheFile() throws Exception {
        var path=directory.resolve(SearchSettings.FILE);
        var policy=new SearchSettings(1,2);
        Files.writeString(path,new Gson().toJson(policy));
        assertEquals(policy,SearchSettings.load(directory));
        var oversized=" ".repeat(ConfigFile.LIMIT)+new Gson().toJson(SearchSettings.DEFAULT);
        Files.writeString(path,oversized);
        assertThrows(IOException.class,()->new ConfigFile(directory,SearchSettings.FILE).read());
        var failure=assertThrows(IllegalStateException.class,()->SearchSettings.load(directory));
        assertInstanceOf(IOException.class,failure.getCause());
        assertEquals(oversized,Files.readString(path));
    }

    @Test void startupSwitchesUseTheSameFileBoundAsTheirEditor() throws Exception {
        var path=directory.resolve(FeatureSettings.FILE);
        var oversized="#"+"a".repeat(ConfigFile.LIMIT)+"\nnavigation.wayfinder=false\n";
        Files.writeString(path,oversized);
        assertThrows(IOException.class,()->new ConfigFile(directory,FeatureSettings.FILE).read());
        assertThrows(IOException.class,()->FeatureSettings.load(directory));
        assertEquals(oversized,Files.readString(path));
    }
}
