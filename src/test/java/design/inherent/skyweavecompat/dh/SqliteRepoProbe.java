package design.inherent.skyweavecompat.dh;

import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;

/** Apply the actual Mixin to the original repository and execute its native schema/open path. */
public final class SqliteRepoProbe {
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.SERVER);
        Mixins.addConfiguration("dh-sqlite-test.mixins.json");
        boolean initialization = args.length > 1 && args[1].equals("initialization");
        if (initialization) Mixins.addConfiguration("dh-initialization-repo-test.mixins.json");
        String target = "com.seibel.distanthorizons.core.sql.repo.AbstractDhRepo";
        var loader = new ClassLoader(SqliteRepoProbe.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                // The original schema updater and DTO interfaces share the repo's loader identity.
                if (!name.startsWith("com.seibel.distanthorizons.core.sql.")) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    var loaded = findLoadedClass(name);
                    if (loaded == null) try (var stream = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (stream == null) throw new ClassNotFoundException(name);
                        byte[] original = stream.readAllBytes();
                        byte[] bytes = name.equals(target) ? transformer.transformClassBytes(name, name, original) : original;
                        if (name.equals(target) && java.util.Arrays.equals(bytes, original))
                            throw new AssertionError("The actual repository Mixin was not applied");
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException failure) { throw new ClassNotFoundException(name, failure); }
                    if (resolve) resolveClass(loaded);
                    return loaded;
                }
            }
        };
        var root = Files.createTempDirectory("skyweave-sqlite-repo-");
        var report = new JsonObject();
        boolean passed = false;
        try {
            var folder = root;
            for (int i = 0; i < 5; i++) folder = folder.resolve("x".repeat(56) + i);
            Files.createDirectories(folder);
            var file = folder.resolve("DistantHorizons.sqlite").toFile();
            var type = Class.forName("com.seibel.distanthorizons.core.sql.repo.FullDataSourceV2Repo", true, loader);
            String expected = SqlitePaths.connection("jdbc:dh_sqlite:" + file.getAbsolutePath(), file);
            var field = type.getSuperclass().getDeclaredField("connectionString"); field.setAccessible(true);
            for (int i = 0; i < 2; i++) {
                Object repo = type.getConstructor(String.class, java.io.File.class).newInstance("jdbc:dh_sqlite", file);
                try {
                    if (!expected.equals(field.get(repo))) throw new AssertionError("Native repository published the wrong connection URL");
                    if (!file.isFile()) throw new AssertionError("Native repository did not create its original database");
                } finally { ((AutoCloseable) repo).close(); }
            }
            report.addProperty("passed", true);
            report.addProperty("databasePathCharacters", file.getAbsolutePath().length());
            report.addProperty("mixinApplied", true);
            report.addProperty("nativeRepositoryOpenAndReopen", true);
            report.addProperty("initializationGuard", initialization);
            report.addProperty("windows", System.getProperty("os.name", "").startsWith("Windows"));
            report.addProperty("scope", "Original repository, actual Mixin and native schema/open/reopen on this host; no production-loader or foreign-host qualification");
            passed = true;
        } catch (Throwable failure) {
            report.addProperty("passed", false); report.addProperty("error", failure.toString());
            report.addProperty("retainedFailureRoot", root.toString()); throw failure;
        } finally {
            if (args.length >= 1) {
                var output = Path.of(args[0]); Files.createDirectories(output.toAbsolutePath().getParent());
                Files.writeString(output, report + "\n");
            }
            System.out.println("DH_SQLITE_REPO_OBSERVATION " + report);
            if (passed) try (var paths = Files.walk(root)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
