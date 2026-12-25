package design.inherent.skyweaveprison.state;

import java.util.*;

/** Shared mappings and personal facts have one authority; reverse lookup is always derived. */
public final class NodeLedger {
    public record Position(int x, int y, int z) {
        public Position { if (Math.abs((long)x)>29_999_984 || Math.abs((long)z)>29_999_984 || y < -2048 || y > 2048) throw new IllegalArgumentException("Position is outside supported world bounds"); }
    }
    public record Destination(String world, String dimension, String provider, String profile, String cluster, String island, boolean satellite, Position landing) {
        public Destination(String world,String dimension,String provider,String profile,String cluster,Position landing) {
            this(world,dimension,provider,profile,cluster,cluster,false,landing);
        }
        public Destination {
            UUID.fromString(world);
            requireId(dimension); requireId(provider); requireName(profile); requireId(cluster);requireId(island);
            if((satellite&&cluster.equals(island))||(!satellite&&!cluster.equals(island)))throw new IllegalArgumentException("Main destinations use the cluster ID; satellites need a distinct island ID");
            if(!profile.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid generation-profile identity");
            Objects.requireNonNull(landing);
        }
        public String key() { return world + "/" + dimension + "/" + provider + "/" + profile + "/" + cluster + "/" + island; }
    }
    public record Node(String id, Position position, Destination destination) {
        public Node { requireId(id); Objects.requireNonNull(position); }
    }
    public record Personal(boolean discovered, boolean stabilized, boolean awakened) {
        public static final Personal INERT = new Personal(false,false,false);
        public boolean ready() { return discovered && stabilized && awakened; }
    }
    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Personal>> personal = new HashMap<>();
    private final Map<UUID, Set<String>> visits = new HashMap<>();
    private final UUID world;
    public NodeLedger(UUID world) { this.world = Objects.requireNonNull(world); }
    public UUID world() { return world; }
    public Map<String, Node> nodes() { return Map.copyOf(nodes); }
    public Map<UUID, Map<String, Personal>> personal() {
        var result = new HashMap<UUID, Map<String, Personal>>(); personal.forEach((p,v)->result.put(p,Map.copyOf(v))); return Map.copyOf(result);
    }
    public record HistoryCounts(long visits,long discoveries,long authoredDestinations) {}
    public HistoryCounts history(UUID player) {
        long visited=0,discovered=0,authored=0;
        for(String key:visits.getOrDefault(player,Set.of())){
            if(key.startsWith(world+"/court/")){
                if(key.endsWith("/VISIT"))visited++;
                else if(key.endsWith("/DISCOVERY"))discovered++;
            }else authored++;
        }
        return new HistoryCounts(visited,discovered,authored);
    }
    public Map<UUID, Set<String>> visits() {
        var result = new HashMap<UUID, Set<String>>(); visits.forEach((p,v)->result.put(p,Set.copyOf(v))); return Map.copyOf(result);
    }
    public void place(String id, Position position) {
        if (nodes.containsKey(id)) throw new IllegalArgumentException("Node already exists; inspect or remove it explicitly");
        if (nodes.size()>=128) throw new IllegalArgumentException("This foundation supports at most 128 authored nodes");
        if (nodes.values().stream().anyMatch(n -> n.position.equals(position))) throw new IllegalArgumentException("A node already occupies this position");
        nodes.put(id,new Node(id,position,null));
    }
    public void bind(String id, Destination destination, boolean replace) {
        var node = node(id);
        if (!world.toString().equals(destination.world)) throw new IllegalArgumentException("Destination belongs to a different saved world");
        if (node.destination != null && !replace) throw new IllegalArgumentException("Node is bound; use explicit replace after inspecting it");
        if (reverse(destination.key()).filter(other -> !other.id.equals(id)).isPresent())
            throw new IllegalArgumentException("That cluster already has a canonical node");
        nodes.put(id,new Node(id,node.position,destination));
    }
    public void unbind(String id) { var node=node(id); nodes.put(id,new Node(id,node.position,null)); }
    public void remove(String id) { node(id); nodes.remove(id); /* Personal earned facts survive author removal. */ }
    public Node node(String id) { var node=nodes.get(id); if(node==null)throw new IllegalArgumentException("Unknown node: "+id); return node; }
    public Optional<Node> at(Position position) { return nodes.values().stream().filter(n -> n.position.equals(position)).findFirst(); }
    public Optional<Node> reverse(String destinationKey) { return nodes.values().stream().filter(n -> n.destination!=null && n.destination.key().equals(destinationKey)).findFirst(); }
    public Personal state(UUID player, String node) { return personal.getOrDefault(player,Map.of()).getOrDefault(node,Personal.INERT); }
    public void state(UUID player,String node,Personal value) {
        node(node);Objects.requireNonNull(player);Objects.requireNonNull(value);
        var states=personal.computeIfAbsent(player,p->new HashMap<>());
        if(!states.containsKey(node)&&states.size()>=4096)throw new IllegalArgumentException("Personal node history is full; inspect it before adding new nodes");
        states.put(node,value);
    }
    public void visit(UUID player,String key) {
        if (reverse(key).isEmpty()) throw new IllegalArgumentException("Visit has no current destination mapping");
        if(!visited(player,key)&&visits.getOrDefault(player,Set.of()).size()>=4096)throw new IllegalArgumentException("Personal prison history is full; inspect it before adding more mappings");
        visits.computeIfAbsent(player,p->new HashSet<>()).add(key);
    }
    /** Generated facts have no authored node dependency. Their namespace cannot match a dimension ID. */
    public enum Fact { VISIT, DISCOVERY }
    public record Island(String profile, design.inherent.skyweaveprison.world.MainIslands.Key key) {
        public Island {
            if (!profile.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Invalid island profile");
            Objects.requireNonNull(key);
        }
        String path(Fact fact) {
            if(!key.destination().isEmpty())return "/court/"+profile+"/regional/"+key.destination()+"/"+fact.name();
            return "/court/"+profile+"/"+key.cellX()+"/"+key.cellZ()+"/"+key.seed()+"/"+fact.name();
        }
    }
    public boolean earn(UUID player,Island island,Fact fact) {
        var key=world+island.path(fact);
        if (visited(player,key)) return false;
        var history=visits.computeIfAbsent(player,p->new HashSet<>());
        if (history.size()>=4096) throw new IllegalArgumentException("Personal prison history is full");
        return history.add(key);
    }
    public boolean earned(UUID player,Island island,Fact fact) {
        return visited(player,world+island.path(fact));
    }
    public boolean eligible(UUID player,Island island) {
        return earned(player,island,Fact.VISIT) && earned(player,island,Fact.DISCOVERY);
    }
    public boolean visited(UUID player,String key) { return visits.getOrDefault(player,Set.of()).contains(key); }
    public boolean eligible(UUID player,String node) { var n=node(node); return n.destination!=null && state(player,node).ready() && visited(player,n.destination.key()); }
    /** Loading keeps historical personal facts, including facts for explicitly removed nodes. */
    public void restorePersonal(UUID player, Map<String, Personal> states, Set<String> knownVisits) {
        if(states.size()>4096 || knownVisits.size()>4096)throw new IllegalArgumentException("Personal prison record exceeds supported limits");
        states.keySet().forEach(NodeLedger::requireId);
        for(var visit:knownVisits)if(visit==null||visit.length()>1024||!visit.startsWith(world+"/"))throw new IllegalArgumentException("Invalid saved destination visit");
        personal.put(player,new HashMap<>(states)); visits.put(player,new HashSet<>(knownVisits));
    }
    private static void requireId(String id) {
        if(id==null || id.length()>128 || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Use a namespaced node, dimension, or cluster ID");
    }
    private static void requireName(String value) {
        if(value==null || value.isBlank() || value.length()>256)throw new IllegalArgumentException("Missing or oversized provider/profile identity");
    }
}
