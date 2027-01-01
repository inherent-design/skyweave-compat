package design.inherent.skyweavecompat.terrain;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import design.inherent.reform.minecraft.command.SearchCommands;
import design.inherent.reform.minecraft.command.SearchRecipient;
import design.inherent.reform.operation.SearchReport;
import design.inherent.reform.operation.WorkBudget;
import design.inherent.reform.owner.PolicyRefusal;
import design.inherent.skyweavecompat.ServerReplies;
import design.inherent.skyweavecompat.configuration.SettingsReload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.core.BlockPos;
import java.util.*;
import java.util.concurrent.*;

/** Natural member lookup and resumable discovery. Only the level thread publishes results. */
public final class RegionalLocator {
    private static final int SIDE = 4096;
    private static final int LIMIT = 29_999_984;
    private final Map<MinecraftServer, State> servers = new IdentityHashMap<>();
    private final SearchCommands<Match> reporting = new SearchCommands<>("skyweave islands", source -> {
        var state = servers.get(source.getServer());
        return Optional.ofNullable(state == null ? null : state.job).map(job -> job.publication);
    });
    private static final class State {
        final Executor replies;
        final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(4), task -> {
                    var thread = new Thread(task, "Skyweave island metadata"); thread.setDaemon(true); return thread;
                });
        final WorkBudget work;
        Job job;

        State(MinecraftServer server) {
            replies = ServerReplies.forServer(server);
            work = new WorkBudget(1, () -> SettingsReload.requireThread(server));
        }
    }
    private record Match(IslandAccess.Main main, long distanceSquared) {
        String id() { return main.id().key(); }
    }
    private record Snapshot(int visited, int total, long matches, List<Match> results) {
        boolean complete() { return visited == total; }
    }
    private static final class Job {
        final SearchRecipient recipient;
        final SearchReport<Match> report;
        final SearchCommands.Job<Match> publication;
        final WorkBudget.Group work;
        final net.minecraft.server.level.ServerLevel level;
        final ResourceKey<Level> dimension;
        final IslandAccess islands;
        final int x, z, radius;
        final Filter filter;
        final IslandSearch<Match> search;
        List<Match> published = List.of();
        volatile boolean cancelled;

        Job(CommandSourceStack source, IslandAccess islands, int radius, Filter filter, WorkBudget.Group work) {
            recipient = SearchRecipient.capture(source, 2);
            level = recipient.level();
            dimension = level.dimension();
            this.islands = islands;
            this.radius = radius;
            this.filter = filter;
            var origin = BlockPos.containing(recipient.origin());
            x = origin.getX();
            z = origin.getZ();
            search = new IslandSearch<>(x, z, radius, SIDE, 0,
                    Comparator.comparingLong(Match::distanceSquared).thenComparing(Match::id));
            this.work = work;
            report = new SearchReport<>(SearchReport.Limits.STANDARD, () -> SettingsReload.requireThread(level.getServer()));
            observe(new Snapshot(0, search.total(), 0, List.of()));
            publication = new SearchCommands.Job<>(recipient, report, work, match -> result(this, match), () -> cancel(this));
        }

        void observe(Snapshot current) {
            published = current.results();
            report.observe(new SearchReport.Progress(current.visited(), current.visited(), 0, OptionalLong.of(current.total())),
                    current.matches(), current.results());
        }
    }

    public static void register() {
        var locator = new RegionalLocator();
        NeoForge.EVENT_BUS.addListener(locator::commands);
        NeoForge.EVENT_BUS.addListener(locator::tick);
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
            var state = locator.servers.get(level.getServer());
            if (state != null && state.job != null && state.job.dimension.equals(level.dimension())) {
                cancel(state.job);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            var state = locator.servers.remove(event.getServer());
            if (state != null) {
                if (state.job != null) cancel(state.job);
                state.worker.shutdownNow();
            }
        });
    }
    private void commands(RegisterCommandsEvent event) {
        // Brigadier merges identical roots. Permission checks belong on the privileged children.
        var reports = SearchCancellation.bind(reporting.branch(), source -> {
            var state = servers.get(source.getServer());
            var job = state == null ? null : state.job;
            if (job == null || !job.islands.active() || job.cancelled || job.report.status().terminal() || job.level != source.getLevel()) return null;
            return new SearchCancellation.Active(job.report.id(), job.recipient, () -> cancel(job));
        }).build();
        var islands = Commands.literal("islands")
                .executes(ctx -> local(ctx.getSource(), "here"))
                .then(Commands.literal("here").executes(ctx -> local(ctx.getSource(), "here")))
                .then(Commands.literal("nearby").requires(s -> s.hasPermission(2))
                        .executes(ctx -> start(ctx.getSource(), 2048, ""))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 131072))
                                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"), ""))))
                .then(Commands.literal("cluster").requires(s -> s.hasPermission(2))
                        .executes(ctx -> local(ctx.getSource(), "cluster"))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (var match : published(ctx.getSource()))
                                        if (match.id().startsWith(builder.getRemaining())) builder.suggest(match.id());
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> recall(ctx.getSource(), StringArgumentType.getString(ctx, "id")))));
        for (String view : List.of("inspect", "ores", "details"))
            islands.then(Commands.literal(view).requires(s -> s.hasPermission(2)).executes(ctx -> local(ctx.getSource(), view)));
        for (var child : reports.getChildren()) {
            var guarded = child.createBuilder().requires(source -> source.hasPermission(2) && child.canUse(source));
            child.getChildren().forEach(guarded::then);
            islands.then(guarded);
        }
        islands.then(Commands.literal("search").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 131072))
                            .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"), ""))
                            .then(Commands.argument("filters", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    var source = ctx.getSource();
                                    if (!source.hasPermission(2)) return builder.buildFuture();
                                    String remaining = builder.getRemaining();
                                    int offset = remaining.lastIndexOf(' ') + 1;
                                    var tail = builder.createOffset(builder.getStart() + offset);
                                    try {
                                        var anchors = IslandAccess.open(source.getLevel()).anchors();
                                        for (String option : Filter.suggestions(remaining, anchors)) tail.suggest(option);
                                    } catch (IslandAccess.Unavailable ignored) {
                                        // A missing level binding offers no candidates.
                                    }
                                    return tail.buildFuture();
                                })
                                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"),
                                        StringArgumentType.getString(ctx, "filters"))))));
        if (design.inherent.skyweavecompat.SkyweaveCommands.free(event,"islands"))
            event.getDispatcher().register(Commands.literal("skyweave").then(islands));
        if (event.getDispatcher().getRoot().getChild("islands") == null)
            event.getDispatcher().register(islands);
    }

    private List<Match> published(CommandSourceStack source) {
        var state = servers.get(source.getServer());
        var job = state == null ? null : state.job;
        return job != null && job.islands.active() && job.recipient.owns(source) ? job.published : List.of();
    }

    private int recall(CommandSourceStack source, String id) {
        for (var match : published(source)) {
            if (!match.id().equals(id)) continue;
            var main = match.main();
            var selected = main.selected();
            var answer = describe(main.id(), main.profile(), main.center()).copy().append("\n")
                    .append(axes(selected.origin(), selected.landscape(), selected.water()));
            if (source.getPlayer() != null && source.hasPermission(2)) answer.append("\n  ").append(travelDraft(main.center()));
            source.sendSuccess(() -> answer, false);
            return 1;
        }
        return fail(source, "region.unknown");
    }

    private int local(CommandSourceStack source, String view) {
        var server = source.getServer();
        try {
            var recipient = SearchRecipient.capture(source, view.equals("here") ? 0 : 2);
            var islands = IslandAccess.open(recipient.level());
            var pos = BlockPos.containing(recipient.origin());
            var state = servers.computeIfAbsent(server, State::new);
            state.worker.execute(() -> {
                Component answer;
                try {
                    var runs = view.equals("ores") ? islands.mining(pos) : islands.column(pos);
                    answer = inspect(view, pos, runs);
                } catch (RuntimeException error) {
                    state.replies.execute(() -> {
                        if (servers.get(server) != state || !islands.active()) return;
                        recipient.current().ifPresent(s -> fail(s, "region.unavailable"));
                    });
                    return;
                }
                state.replies.execute(() -> {
                    if (servers.get(server) != state || !islands.active()) return;
                    recipient.current().ifPresent(s -> s.sendSuccess(() -> answer, false));
                });
            });
            return 1;
        } catch (IslandAccess.Unavailable error) {
            return fail(source, "unsupported");
        } catch (PolicyRefusal error) {
            return fail(source, "region.source");
        } catch (RejectedExecutionException error) {
            return fail(source, "busy");
        }
    }

    static Optional<IslandAccess.Layer> nearest(List<IslandAccess.Layer> rows, int y) {
        // A player's Y is the first block above their floor. Prefer that floor across a gap.
        return rows.stream().filter(row -> row.run().material().equals("SOLID"))
                .filter(row -> distance(row.run(), y) <= 256)
                .min(Comparator.comparingInt((IslandAccess.Layer row) -> distance(row.run(), y))
                        .thenComparingInt(row -> row.run().min()));
    }

    private static int distance(IslandAccess.Run run, int y) {
        return Math.max(0, Math.max(run.min() - y, y - run.end() + 1));
    }

    private static Component inspect(String view, BlockPos pos, List<IslandAccess.Layer> rows) {
        var layer = nearest(rows, pos.getY()).orElse(null);
        if (layer == null) return text("here.empty");
        var center = layer.center();
        var run = layer.run();
        var local = LocatorText.fields("islands", "here.center", center.getX(), center.getY(), center.getZ()).copy()
                .append("\n").append(LocatorText.fields("islands", "region.layer", label(layer.profile()), run.min(), run.end() - 1));
        if (view.equals("here")) return local;
        var place = layer.place();
        if (view.equals("cluster")) return describe(run.id(), layer.profile(), center).copy().append("\n")
                .append(axes(place.origin(), place.landscape(), place.water()));
        if (view.equals("ores")) {
            var guide = layer.guide().orElse(null);
            if (guide == null) return text("here.no_guide");
            var report = text("here.ores").copy()
                    .append("\n").append(LocatorText.fields("islands", guide.platinum() ? "here.platinum" : "here.deep", guide.low(), guide.high()))
                    .append("\n").append(LocatorText.fields("islands", "here.targets", guide.gold(), guide.iron()))
                    .append("\n").append(text("region.guide", pos.getX(), pos.getZ()));
            if (java.util.stream.IntStream.of(guide.low(), guide.high(), guide.gold(), guide.iron())
                    .anyMatch(y -> rows.stream().noneMatch(row -> row.run().id().equals(run.id())
                            && row.run().material().equals("SOLID") && row.run().contains(y))))
                report.append("\n").append(text("region.outside"));
            return report;
        }
        return local.append("\n").append(axes(place.origin(), place.landscape(), place.water()))
                .append("\n").append(LocatorText.fields("islands", "region.reference", pos.getY(), layer.reference(), layer.depth()))
                .append("\n").append(LocatorText.fields("islands", "region.member", label(layer.role()), run.id().key()))
                .append("\n  ").append(action("here.all", "ores"));
    }

    private static Component axes(String origin, String landscape, String water) {
        return LocatorText.fields("islands", "region.axes", label(origin), label(landscape), label(water));
    }

    private static Component describe(IslandAccess.Id id, String profile, BlockPos center) {
        return LocatorText.fields("islands", "here.center", center.getX(), center.getY(), center.getZ()).copy().append("\n")
                .append(LocatorText.fields("islands", "region.cluster", label(profile), Long.toHexString(id.cluster()), id.member(), id.fragment()));
    }

    private static String label(String key) {
        return key.replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    static ClickEvent travelSuggestion(BlockPos at) {
        return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + at.getX() + " " + at.getY() + " " + at.getZ());
    }

    static Component travelDraft(BlockPos at) {
        var suggestion = travelSuggestion(at);
        return text("region.draft").copy().withStyle(style -> style.withColor(ChatFormatting.YELLOW)
                .withClickEvent(suggestion)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, text("region.draft_hint", suggestion.getValue()))));
    }

    record Filter(Map<String,String> values) {
        private static final Map<String,java.util.function.Function<IslandAccess.Anchor,String>> FIELDS = Map.of(
                "profile", IslandAccess.Anchor::profile, "origin", IslandAccess.Anchor::origin,
                "landscape", IslandAccess.Anchor::landscape, "water", IslandAccess.Anchor::water);

        boolean possible(List<IslandAccess.Anchor> anchors) { return anchors.stream().anyMatch(this::matches); }

        static List<String> suggestions(String remaining, List<IslandAccess.Anchor> anchors) {
            int start = remaining.lastIndexOf(' ') + 1;
            var partial = remaining.substring(start);
            Filter used;
            try { used = parse(remaining.substring(0, start)); }
            catch (IllegalArgumentException invalid) { return List.of(); }
            var options = new TreeSet<String>();
            for (var anchor : anchors) {
                if (!used.matches(anchor)) continue;
                FIELDS.forEach((field, read) -> {
                    if (used.values.containsKey(field)) return;
                    String option = field + "=" + read.apply(anchor).toLowerCase(Locale.ROOT);
                    if (option.startsWith(partial)) options.add(option);
                });
            }
            return List.copyOf(options);
        }

        static Filter parse(String raw) {
            var values = new HashMap<String,String>();
            for (String token : raw.strip().split("\\s+")) {
                if (token.isEmpty()) continue;
                int separator = token.indexOf('=');
                if (separator < 1) throw new IllegalArgumentException("Missing filter value");
                String field = token.substring(0, separator);
                String value = token.substring(separator + 1);
                if (!FIELDS.containsKey(field) || !value.matches("[a-z0-9_.:/-]{1,128}")
                        || values.putIfAbsent(field, value) != null)
                    throw new IllegalArgumentException("Invalid island filter");
            }
            return new Filter(Map.copyOf(values));
        }
        boolean accepts(IslandAccess.Main main) { return matches(main.selected()); }
        private boolean matches(IslandAccess.Anchor anchor) {
            for (var entry : values.entrySet())
                if (!entry.getValue().equalsIgnoreCase(FIELDS.get(entry.getKey()).apply(anchor))) return false;
            return true;
        }
    }

    private int start(CommandSourceStack source, int radius, String raw) {
        try {
            var islands = IslandAccess.open(source.getLevel());
            var filter = Filter.parse(raw);
            if (!filter.possible(islands.anchors())) return fail(source, "region.no_profile");
            var state = servers.computeIfAbsent(source.getServer(), State::new);
            if (state.job != null && (!state.job.report.status().terminal() || state.job.work.pending() != 0))
                return fail(source, "busy");
            var job = new Job(source, islands, radius, filter, state.work.group(1));
            state.job = job;
            source.sendSuccess(() -> text("started", radius).copy().append(" ")
                    .append(action("cancel_action", "cancel " + job.report.id())), false);
            launch(source.getServer(), state, job); return 1;
        } catch (PolicyRefusal refused) {
            return fail(source, "region.source");
        } catch (IslandAccess.Unavailable error) {
            return fail(source, "unsupported");
        } catch (IllegalArgumentException error) {
            return fail(source, "region.filters");
        }
    }
    private static void cancel(Job job) {
        if (job.report.status().terminal()) return;
        job.cancelled = true;
        job.report.requestCancellation(job.report.id());
        job.work.stop();
        if (job.work.pending() == 0) job.report.finish(SearchReport.Outcome.CANCELLED, "Island search cancelled");
    }
    private void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var state = servers.get(server);
        var job = state == null ? null : state.job;
        if (job == null || job.report.status().terminal() || job.cancelled) return;
        if (!job.islands.active() || job.recipient.current().isEmpty()) { cancel(job); return; }
        reporting.notifyMatches(job.publication, server.getTickCount());
        if (job.work.pending() == 0) launch(server, state, job);
    }
    private void launch(MinecraftServer server, State state, Job job) {
        var reservation = job.work.tryReserve().orElseThrow();
        try { state.worker.execute(() -> {
            RuntimeException failure = null;
            try {
                if (!job.cancelled) {
                    var cell = job.search.next();
                    var matches = query(job, cell);
                    job.search.accept(matches, m -> m.distanceSquared() <= (long) job.radius * job.radius);
                }
            } catch (RuntimeException error) { failure = error; }
            Throwable result = failure;
            var snapshot = new Snapshot(job.search.visited(), job.search.total(), job.search.matches(), job.search.results());
            state.replies.execute(() -> {
                reservation.close();
                if (job.cancelled || state.job != job || servers.get(server) != state
                        || !job.islands.active() || job.recipient.current().isEmpty()) { cancel(job); return; }
                if (result != null) {
                    job.work.stop();
                    job.report.finish(SearchReport.Outcome.FAILED, text("region.unavailable").getString());
                    job.recipient.current().ifPresent(source -> source.sendFailure(text("failed", job.report.status().reason())));
                    return;
                }
                job.observe(snapshot);
                if (snapshot.complete()) {
                    job.work.stop();
                    job.report.finish(SearchReport.Outcome.COMPLETE, "");
                    reporting.notifyMatches(job.publication, server.getTickCount());
                    var page = job.report.capture(1).orElseThrow().cursor();
                    job.recipient.current().ifPresent(source -> source.sendSuccess(() ->
                            LocatorText.fields("islands", "region.complete", snapshot.visited(), snapshot.total(), snapshot.matches()).copy().append(" ")
                                    .append(action("results_action", "page at " + page.job() + " " + page.revision() + " 1")), false));
                }
                // The next server tick schedules the next bounded worker slice.
            });
        }); } catch (RejectedExecutionException error) {
            reservation.close();
            job.work.stop();
            job.report.finish(SearchReport.Outcome.FAILED, text("region.unavailable").getString());
            job.recipient.current().ifPresent(source -> source.sendFailure(text("busy")));
        }
    }

    /** Intersecting bounds can appear in adjacent answers. Only the tile containing the center owns the result. */
    private static List<Match> query(Job job, ClusterLayout.Cell cell) {
        int x = Math.multiplyExact(cell.x(), SIDE), z = Math.multiplyExact(cell.z(), SIDE);
        int minX = Math.max(-LIMIT, x), minZ = Math.max(-LIMIT, z);
        int maxX = Math.min(LIMIT, x + SIDE - 1), maxZ = Math.min(LIMIT, z + SIDE - 1);
        if (minX > maxX || minZ > maxZ) return List.of();
        var matches = new ArrayList<Match>();
        for (var main : job.islands.mains(minX, minZ, maxX, maxZ, 256)) {
            var pos = main.center();
            if (pos.getX() < minX || pos.getX() > maxX || pos.getZ() < minZ || pos.getZ() > maxZ
                    || !job.filter.accepts(main)) continue;
            long dx = (long) pos.getX() - job.x, dz = (long) pos.getZ() - job.z;
            matches.add(new Match(main, dx * dx + dz * dz));
        }
        return matches;
    }

    private static Component result(Job job, Match match) {
        var pos = match.main().center();
        int dx = pos.getX() - job.x, dz = pos.getZ() - job.z;
        String direction = (dz < 0 ? "N" : dz > 0 ? "S" : "") + (dx < 0 ? "W" : dx > 0 ? "E" : "");
        return result(pos, match.id(), match.main().profile(), Math.round(Math.sqrt(match.distanceSquared())), direction,
                hint -> new HoverEvent(HoverEvent.Action.SHOW_TEXT, hint));
    }

    static Component result(BlockPos pos, String id, String profile, long distance, String direction,
                            java.util.function.Function<Component, HoverEvent> tooltip) {
        var draft = travelSuggestion(pos);
        var hint = tooltip.apply(text("region.draft_hint", draft.getValue()));
        var coordinates = Component.literal("[" + pos.toShortString() + "]")
                .withStyle(style -> style.withColor(ChatFormatting.YELLOW).withClickEvent(draft).withHoverEvent(hint));
        var target = LocatorText.fields("islands", "result", coordinates, distance, direction, label(profile))
                .withStyle(style -> style.withClickEvent(draft).withHoverEvent(hint));
        var details = action("here.details", "cluster " + id).copy()
                .withStyle(style -> style.withHoverEvent(tooltip.apply(text("region.hover", id))));
        return target.append("  ").append(details);
    }

    private static Component action(String label, String suffix) {
        return LocatorText.action("islands", label, suffix);
    }
    private static Component text(String key, Object... args) {
        return LocatorText.text("islands", key, args);
    }
    private static int fail(CommandSourceStack source, String key) { source.sendFailure(text(key)); return 0; }
    private RegionalLocator() {}
}
