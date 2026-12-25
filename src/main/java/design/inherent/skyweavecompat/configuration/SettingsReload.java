package design.inherent.skyweavecompat.configuration;

import static design.inherent.skyweavecompat.SkyweaveCommands.row;
import design.inherent.reform.definition.DocumentId;
import design.inherent.reform.minecraft.command.SearchRecipient;
import design.inherent.reform.neoforge.configuration.ServerPolicyCommands;
import design.inherent.reform.minecraft.configuration.ServerSettings;
import design.inherent.reform.owner.ApplicationEffects;
import design.inherent.reform.owner.CommitReceipt;
import design.inherent.reform.owner.LiveApplication;
import design.inherent.skyweavecompat.SkyweaveCompat;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Authored command destinations only; there is no caller-selected path or generic config mutation. */
public final class SettingsReload {
    public static <T> void registerPolicy(String destination, String filename, design.inherent.reform.definition.Schema<T> definition,
            Function<MinecraftServer, SettingsPolicy<T>> domain) {
        if (!definition.id().equals(DocumentId.parse(SettingsCatalog.file(filename).id())))
            throw new IllegalArgumentException("Policy definition and native source differ");
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var owner = domain.apply(event.getServer());
            var container = ModList.get().getModContainerById(SkyweaveCompat.ID).orElseThrow();
            var store = ReformDocuments.json(FMLPaths.CONFIGDIR.get(), filename, definition);
            var application = new LiveApplication<T>(owner::matches, owner::publish);
            ServerSettings.forServer(event.getServer()).serverPolicy(design.inherent.reform.neoforge.configuration.NeoForgeServerRegistration.of(container), store, ApplicationEffects.OWNER_PUBLICATION, application);
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            var root = event.getDispatcher().getRoot().getChild("skyweave");
            var settings = root == null ? null : root.getChild("settings");
            if (settings != null && (settings.getChild(destination) != null
                    || settings.getChild("limits") != null && settings.getChild("limits").getChild(destination) != null)) {
                com.mojang.logging.LogUtils.getLogger().warn("Another owner registered settings for {}", destination);
                return;
            }
            var live = Commands.literal("reload-live")
                    .executes(ctx -> reload(ctx.getSource(), destination, definition.id(), domain));
            var editor=ServerPolicyCommands.branch(destination,definition,3);
            var available=editor.getRequirement();
            editor.requires(source->design.inherent.skyweavecompat.SkyweaveCommands.admin(source) && available.test(source));
            event.getDispatcher().register(Commands.literal("skyweave").then(Commands.literal("settings")
                    .requires(source -> source.hasPermission(2))
                    .executes(ctx -> design.inherent.skyweavecompat.SkyweaveCommands.help(ctx.getSource(), "settings"))
                    .then(editor.then(live))
                    .then(Commands.literal("limits").then(Commands.literal(destination)
                            .executes(ctx->limits(ctx.getSource(),domain))))));
        });
    }

    private static <T> int limits(CommandSourceStack source,Function<MinecraftServer,SettingsPolicy<T>> domain) {
        var policy=domain.apply(source.getServer()).read(()->source.hasPermission(2)).value();
        var report=Component.empty();
        if(policy instanceof design.inherent.skyweavecompat.terrain.structure.SearchSettings s) {
            report.append("Structure search limits").append(row("Candidates per batch",s.membershipBatchSize()))
                    .append(row("Concurrent start requests",s.concurrentChunks())).append(row("Tick budget",s.tickBudgetMillis()+" ms"));
        } else if(policy instanceof design.inherent.skyweavecompat.wayfinder.WayfinderSettings w) {
            report.append("Wayfinder limits").append(row("Required level",2)).append(row("Cooldown",w.cooldownTicks()+" ticks"))
                    .append(row("Landing search height",w.placementLookupHeight()+" blocks")).append(row("Steps per tick",w.stepsPerTick()))
                    .append(row("Concurrent requests",w.concurrentRequests())).append(row("Destination timeout",w.requestTimeoutTicks()+" ticks"))
                    .append(row("Blocked entries",w.blockedBlocks().size()));
        } else {source.sendFailure(Component.literal("Running limits unavailable."));return 0;}
        source.sendSuccess(()->report,false);return 1;
    }

    private static <T> int reload(CommandSourceStack source, String destination, DocumentId definition,
            Function<MinecraftServer, SettingsPolicy<T>> domain) {
        try {
            var server = source.getServer();
            var recipient = SearchRecipient.capture(source, 3);
            var document = ServerSettings.admittedDocument(server, definition)
                    .orElseThrow(() -> new IllegalStateException("Policy is unavailable in this server context"));
            var owner = domain.apply(server);
            var before = owner.read(() -> source.hasPermission(3)).revision();
            document.reloadFromSaved(source, 3).whenComplete((receipt, failure) -> server.execute(() ->
                    recipient.current().ifPresent(current -> {
                        if (failure != null) refuse(current, destination, reason(failure));
                        else if (receipt.application() != CommitReceipt.Application.APPLIED) {
                            String message = receipt.applicationReport().issues().stream().findFirst()
                                    .or(() -> receipt.persistenceReport().issues().stream().findFirst())
                                    .map(issue -> issue.fallback()).orElse(receipt.application().name());
                            refuse(current, destination, message);
                        } else {
                            boolean changed = before != owner.read(() -> current.hasPermission(3)).revision();
                            current.sendSuccess(() -> Component.translatable(changed ? "skyweave_compat.settings.policy_reloaded"
                                    : "skyweave_compat.settings.policy_unchanged", destination), false);
                        }
                    })));
            return 1; // Admission only. The later native reply carries the actual application outcome.
        } catch (RuntimeException failure) {
            refuse(source, destination, reason(failure));
            return 0;
        }
    }

    private static void refuse(CommandSourceStack source, String destination, String message) {
        source.sendFailure(Component.translatable("skyweave_compat.settings.policy_refused", destination,
                message.length() <= 512 ? message : message.substring(0, 512) + "…"));
    }

    private static String reason(Throwable failure) {
        while (failure instanceof CompletionException && failure.getCause() != null) failure = failure.getCause();
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    public static void requireThread(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Settings must run on the owning server thread");
    }
    private SettingsReload() {}
}
