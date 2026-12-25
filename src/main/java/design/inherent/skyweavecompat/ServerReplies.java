package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.configuration.SettingsReload;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;

/** Returns worker results to the running server. The owning command still checks the job and recipient. */
public final class ServerReplies {
    private ServerReplies() {}

    public static Executor forServer(MinecraftServer server) {
        SettingsReload.requireThread(server);
        return onOwner(server, server::isRunning);
    }

    static Executor onOwner(Executor dispatcher, BooleanSupplier running) {
        Thread owner = Thread.currentThread();
        // During shutdown Minecraft can run execute() inline on the submitting worker.
        // Check inside the callback, including work queued before stop. Never resolve a recipient here off-thread.
        return reply -> dispatcher.execute(() -> {
            if (Thread.currentThread() == owner && running.getAsBoolean()) reply.run();
        });
    }
}
