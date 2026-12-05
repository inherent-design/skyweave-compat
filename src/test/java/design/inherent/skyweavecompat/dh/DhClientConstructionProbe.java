package design.inherent.skyweavecompat.dh;

import com.google.gson.JsonObject;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Original client-level constructor with a deliberately inaccessible DB, before renderer allocation. */
public final class DhClientConstructionProbe {
    public static void main(String[] args) throws Throwable {
        boolean foreign = args.length > 1 && args[1].equals("foreign");
        boolean repaired = foreign || args.length > 1 && args[1].equals("repaired");
        ClassLoader loader = repaired ? new DhInitializationProbeLoader() : DhClientConstructionProbe.class.getClassLoader();
        var root = Files.createTempDirectory("skyweave-dh-constructor-");
        var report = new JsonObject(); Object network = null; Object[] visible = {null}; Object[] published = {null};
        Object[] replaceOnRollback = {null}; boolean passed = false;
        try {
            var shared = Class.forName("com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftSharedWrapper", true, loader);
            var client = Class.forName("com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftClientWrapper", true, loader);
            var factory = Class.forName("com.seibel.distanthorizons.core.wrapperInterfaces.IWrapperFactory", true, loader);
            var bindable = Class.forName("com.seibel.distanthorizons.coreapi.interfaces.dependencyInjection.IBindable", true, loader);
            var injectorType = Class.forName("com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector", true, loader);
            var injector = injectorType.getField("INSTANCE").get(null);
            for (Class<?> type : new Class<?>[]{shared, client, factory}) {
                var wrapper = Proxy.newProxyInstance(loader, new Class<?>[]{type}, (proxy, method, values) -> switch (method.getName()) {
                    case "getDelayedSetupComplete", "isServerThreadHealthy", "clientConnectedToDedicatedServer" -> true;
                    case "getInstallationDirectory" -> root.toFile();
                    case "createGenericRenderer" -> throw new IllegalStateException("controlled client renderer initialization failure");
                    case "toString" -> "controlled constructor platform";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == values[0];
                    default -> primitiveDefault(method.getReturnType());
                });
                injectorType.getMethod("bind", Class.class, bindable).invoke(injector, type, wrapper);
            }
            // Native queues register their debug ownership during construction, before any SQL.
            // Keep that real registry; a draw would exceed this headless pre-render failure fixture.
            var debugType = Class.forName("com.seibel.distanthorizons.core.render.renderer.AbstractDebugWireframeRenderer", true, loader);
            var debug = Class.forName("design.inherent.skyweavecompat.dh.DhClientConstructionProbe$HeadlessDebugRegistry", true, loader).getConstructor().newInstance();
            injectorType.getMethod("bind", Class.class, bindable).invoke(injector, debugType, debug);
            Class.forName("com.seibel.distanthorizons.core.config.eventHandlers.presets.ThreadPresetConfigEventHandler", true, loader);
            var levelType = Class.forName("com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper", true, loader);
            int[] foreignReads = {0};
            var level = Proxy.newProxyInstance(loader, foreign ? new Class<?>[]{levelType} : new Class<?>[]{levelType, LevelBinding.class}, (proxy, method, values) -> switch (method.getName()) {
                case "setDhLevel" -> { visible[0] = values[0]; if (values[0] != null) published[0] = values[0]; yield null; }
                case "getDhLevel" -> {
                    if (foreign) { foreignReads[0]++; throw new AssertionError("Unexpected foreign binding read"); }
                    yield visible[0];
                }
                case "skyweave$compareAndSetLevel" -> {
                    if (replaceOnRollback[0] != null) { visible[0] = replaceOnRollback[0]; replaceOnRollback[0] = null; }
                    boolean owned = visible[0] == values[0]; if (owned) visible[0] = values[1]; yield owned;
                }
                case "getDhIdentifier", "getDimensionName" -> "constructor-fault-fixture";
                case "getMinHeight" -> -64;
                case "getMaxHeight" -> 320;
                case "getDelayedSetupComplete" -> true;
                case "toString" -> "controlled constructor level";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == values[0];
                default -> primitiveDefault(method.getReturnType());
            });
            var save = Files.createDirectories(root.resolve("save"));
            Files.createDirectories(save.resolve("DistantHorizons.sqlite"));
            var saveType = Class.forName("com.seibel.distanthorizons.core.file.structure.ISaveStructure", true, loader);
            var structure = Proxy.newProxyInstance(loader, new Class<?>[]{saveType}, (proxy, method, values) -> switch (method.getName()) {
                case "getSaveFolder" -> save.toFile();
                case "getPre23SaveFolder" -> root.resolve("absent-legacy").toFile();
                case "toString" -> "controlled SQL failure structure";
                default -> primitiveDefault(method.getReturnType());
            });
            var networkType = Class.forName("com.seibel.distanthorizons.core.multiplayer.client.ClientNetworkState", true, loader);
            network = networkType.getConstructor().newInstance();
            var session = networkType.getMethod("getSession").invoke(network);
            int before = handlers(session);
            var repos = repositories(loader);
            var previousRepos = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
            previousRepos.addAll(repos.keySet());
            var target = Class.forName("com.seibel.distanthorizons.core.level.DhClientLevel", true, loader);
            if (repaired) {
                Class.forName("com.seibel.distanthorizons.core.world.DhClientWorld", false, loader);
                Class.forName("com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper_neoforge", false, loader);
            }
            var constructor = target.getConstructor(saveType, levelType, java.io.File.class, networkType);
            final Object currentNetwork = network;
            Throwable caught = null;
            // The third argument is a directory, not the DB file: native code appends its filename.
            try {
                InitializationRollback.Initializer<Object> create = () -> {
                    try { return constructor.newInstance(structure, level, save.toFile(), currentNetwork); }
                    catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                };
                if (repaired && !foreign) InitializationRollback.initialize(create); else create.create();
            } catch (Throwable failure) { caught = failure; }
            check(caught != null, "Controlled inaccessible DB did not fail");
            Throwable cause = caught; while (cause.getCause() != null) cause = cause.getCause();
            report.addProperty("failure", caught.toString()); report.addProperty("rootCause", cause.toString());
            check(cause.toString().contains("SQLITE_CANTOPEN"), "Did not reach the selected original SQL failure: " + cause);
            int after = handlers(session);
            report.addProperty("handlersBefore", before); report.addProperty("handlersAfterFailure", after);
            report.addProperty("partialLevelPublished", visible[0] != null);
            if (repaired && !foreign) {
                check(after == before && visible[0] == null, "Failed native construction left handlers or its level binding published");
                check(repos.size() == previousRepos.size(), "Failed native database stayed in the global repository registry");
                awaitClosedQueue(published[0]);
                report.addProperty("repairedFailureRetired", true);
                for (int i = 0; i < 5; i++) {
                    Throwable repeated = constructFailure(constructor, structure, level, save, currentNetwork);
                    check(deepest(repeated).toString().contains("SQLITE_CANTOPEN"), "Repeated failure did not preserve the native SQL cause");
                    check(handlers(session) == before && visible[0] == null && repos.size() == previousRepos.size(), "Repeated failure accumulated ownership");
                    awaitClosedQueue(published[0]);
                }
                report.addProperty("repeatedSqlFailuresWithoutAccumulation", 6);
                var levelInterface = Class.forName("com.seibel.distanthorizons.core.level.IDhLevel", true, loader);
                var predecessor = Proxy.newProxyInstance(loader, new Class<?>[]{levelInterface}, (proxy, method, values) -> primitiveDefault(method.getReturnType()));
                visible[0] = predecessor;
                constructFailure(constructor, structure, level, save, currentNetwork);
                check(visible[0] == predecessor, "Failure did not restore the previous binding"); awaitClosedQueue(published[0]);
                report.addProperty("previousBindingRestored", true);
                replaceOnRollback[0] = predecessor; visible[0] = null;
                constructFailure(constructor, structure, level, save, currentNetwork);
                check(visible[0] == predecessor, "Failure overwrote a replacement owner"); awaitClosedQueue(published[0]);
                report.addProperty("replacementBindingPreserved", true); visible[0] = null;
                Files.delete(save.resolve("DistantHorizons.sqlite"));
                Throwable later = constructFailure(constructor, structure, level, save, currentNetwork);
                check(deepest(later).toString().contains("controlled client renderer initialization failure"), "Did not reach the selected later native failure: " + later);
                awaitClosedQueue(published[0]);
                check(handlers(session) == before && visible[0] == null && repos.size() == previousRepos.size(), "Later failure retained native ownership/storage");
                report.addProperty("postDatabaseFailureRetired", true);
            } else {
            check(after > before && visible[0] != null, "Original partial constructor leak not reproduced");
            boolean incomplete = target.getField("clientside").get(visible[0]) == null;
            report.addProperty("partialClientModuleNull", incomplete);
            check(incomplete, "Selected failure did not leave the expected incomplete client module");
            report.addProperty(foreign ? "foreignLevelPublicationUnchanged" : "originalLeakObserved", true);
            report.addProperty("failedRepositoriesRetained", repos.size() - previousRepos.size());
            if (foreign) {
                check(foreignReads[0] == 0, "Adapter read an unowned foreign level binding");
                check(repos.size() == previousRepos.size(), "Independent failed-repository cleanup did not apply");
                report.addProperty("foreignBindingReads", foreignReads[0]);
            } else check(repos.size() > previousRepos.size(), "Original failed repository retention was not reproduced");
            var source = target.getDeclaredField("networkEventSource"); source.setAccessible(true);
            source.get(visible[0]).getClass().getMethod("close").invoke(source.get(visible[0]));
            var queue = target.getDeclaredField("syncOnLoadRequestQueue"); queue.setAccessible(true);
            var future = (CompletableFuture<?>) queue.get(visible[0]).getClass().getMethod("startClosingAsync", boolean.class).invoke(queue.get(visible[0]), true);
            future.get(5, TimeUnit.SECONDS);
            check(handlers(session) == before, "Test teardown did not restore the parent handler count");
            report.addProperty("testOnlyNativeCleanupRestoredHandlers", true);
            for (var repo : java.util.List.copyOf(repos.keySet())) if (!previousRepos.contains(repo)) ((AutoCloseable)repo).close();
            }
            var pools = Class.forName("com.seibel.distanthorizons.core.util.threading.ThreadPoolUtil", true, loader);
            ((java.util.concurrent.ExecutorService) pools.getMethod("getCleanupExecutor").invoke(null)).shutdown();
            report.addProperty("scope", foreign ? "Actual transformed native constructor with an unknown wrapper: no added binding getter or level cleanup, independent failed-repository cleanup retained; factory transformed only, no live game/network claim"
                    : repaired ? "Actual transformed native constructor and SQL failure with controlled platform/save; caller scope invoked directly, factory/binding transformed only; no game/renderer/live network or successful journey qualification"
                    : "Original pinned constructor/failure/handler publication with controlled platform and save path; no game, renderer, live connection or repaired behavior acceptance");
            report.addProperty("passed", true); passed = true;
        } finally {
            if (network != null) network.getClass().getMethod("close").invoke(network);
            visible[0] = null;
            report.addProperty("fixtureRoot", root.toString());
            if (args.length >= 1) { var p = Path.of(args[0]); Files.createDirectories(p.toAbsolutePath().getParent()); Files.writeString(p, report.toString() + "\n"); }
            System.out.println("DH_CLIENT_CONSTRUCTION_OBSERVATION " + report);
            if (passed) try (var paths = Files.walk(root)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
    private static int handlers(Object session) throws Exception {
        var type = Class.forName("com.seibel.distanthorizons.core.network.event.AbstractNetworkEventSource", true, session.getClass().getClassLoader());
        var field = type.getDeclaredField("networkHandlerSetByMessageClass"); field.setAccessible(true);
        int count = 0;
        for (var sources : ((Map<?, ?>) field.get(session)).values())
            for (var values : ((Map<?, ?>) sources).values()) count += ((Set<?>) values).size();
        return count;
    }
    private static Map<?, ?> repositories(ClassLoader loader) throws Exception {
        var type = Class.forName("com.seibel.distanthorizons.core.sql.repo.AbstractDhRepo", true, loader);
        var field = type.getDeclaredField("ACTIVE_CONNECTION_STRINGS_BY_REPO"); field.setAccessible(true);
        return (Map<?, ?>) field.get(null);
    }
    private static Throwable constructFailure(java.lang.reflect.Constructor<?> constructor, Object structure, Object level, Path save, Object network) throws Throwable {
        try {
            InitializationRollback.initialize(() -> {
                try { return constructor.newInstance(structure, level, save.toFile(), network); }
                catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
            });
        } catch (Throwable failure) { return failure; }
        throw new AssertionError("Expected native construction to fail");
    }
    private static Throwable deepest(Throwable failure) {
        while (failure.getCause() != null) failure = failure.getCause(); return failure;
    }
    private static void awaitClosedQueue(Object partial) throws Exception {
        var field = partial.getClass().getDeclaredField("syncOnLoadRequestQueue"); field.setAccessible(true);
        Object queue = field.get(partial);
        var closing = queue.getClass().getSuperclass().getDeclaredField("closingFuture"); closing.setAccessible(true);
        var future = (CompletableFuture<?>) closing.get(queue);
        check(future != null, "Failed level did not initiate native queue retirement"); future.get(5, TimeUnit.SECONDS);
    }
    private static Object primitiveDefault(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0d;
        if (type == float.class) return 0f;
        return null;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static final class HeadlessDebugRegistry extends com.seibel.distanthorizons.core.render.renderer.AbstractDebugWireframeRenderer {
        @Override public void renderBox(com.seibel.distanthorizons.api.objects.render.IDebugBox box) { throw new AssertionError("Unexpected debug draw before SQL failure"); }
        @Override public void endRenderBatch(com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam params) {}
    }
}
