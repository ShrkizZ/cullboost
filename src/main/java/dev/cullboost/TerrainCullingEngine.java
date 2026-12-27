package dev.cullboost;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;

/** Renderer-agnostic terrain culling core. Worker threads only receive immutable snapshots. */
public final class TerrainCullingEngine implements AutoCloseable {
    public enum Direction { DOWN, UP, NORTH, SOUTH, WEST, EAST }
    public enum Confidence { UNKNOWN, LOW, MEDIUM, HIGH, CERTAIN }
    public enum Visibility { VISIBLE, OCCLUDED, UNCERTAIN }

    public record SectionId(int x, int y, int z) {
        public long packed() { return (((long)x & 0x3FFFFFFL)<<38) | (((long)z & 0x3FFFFFFL)<<12) | ((long)y & 0xFFFL); }
        public SectionId offset(int dx,int dy,int dz) { return new SectionId(x+dx,y+dy,z+dz); }
    }
    public record Aabb(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
        public Aabb { if(minX>maxX||minY>maxY||minZ>maxZ) throw new IllegalArgumentException("Invalid AABB"); }
        public double centerX(){return (minX+maxX)*.5;} public double centerY(){return (minY+maxY)*.5;} public double centerZ(){return (minZ+maxZ)*.5;}
        public Aabb union(Aabb b){return new Aabb(Math.min(minX,b.minX),Math.min(minY,b.minY),Math.min(minZ,b.minZ),Math.max(maxX,b.maxX),Math.max(maxY,b.maxY),Math.max(maxZ,b.maxZ));}
        public boolean intersects(Aabb b){return maxX>=b.minX&&minX<=b.maxX&&maxY>=b.minY&&minY<=b.maxY&&maxZ>=b.minZ&&minZ<=b.maxZ;}
    }
    /** Six-bit conservative face connectivity summary. */
    public record OcclusionMask(int bits) {
        public OcclusionMask { bits &= 0x3F; }
        public boolean open(Direction face){return (bits&(1<<face.ordinal()))!=0;}
        public OcclusionMask with(Direction face,boolean open){return new OcclusionMask(open?bits|(1<<face.ordinal()):bits&~(1<<face.ordinal()));}
        public boolean mayConnect(OcclusionMask other,Direction face){return open(face)&&other.open(opposite(face));}
        public static Direction opposite(Direction d){return switch(d){case DOWN->Direction.UP;case UP->Direction.DOWN;case NORTH->Direction.SOUTH;case SOUTH->Direction.NORTH;case WEST->Direction.EAST;case EAST->Direction.WEST;};}
        public static OcclusionMask fullyOpen(){return new OcclusionMask(0x3F);}
        public static OcclusionMask fullyClosed(){return new OcclusionMask(0);}
    }
    public record SectionSnapshot(SectionId id,Aabb bounds,OcclusionMask mask,boolean vegetationOnly,long geometryRevision) {
        public SectionSnapshot { Objects.requireNonNull(id);Objects.requireNonNull(bounds);Objects.requireNonNull(mask); }
    }
    public record Camera(double x,double y,double z,double velocityX,double velocityY,double velocityZ,long frame) {
        public double speedSquared(){return velocityX*velocityX+velocityY*velocityY+velocityZ*velocityZ;}
        public double predictedX(double seconds){return x+velocityX*seconds;}
        public double predictedY(double seconds){return y+velocityY*seconds;}
        public double predictedZ(double seconds){return z+velocityZ*seconds;}
    }
    public record Decision(SectionId section,Visibility visibility,Confidence confidence,String reason,long frame,boolean predicted) {
        /** Unknown or weak evidence always renders. */
        public boolean shouldRender(){return visibility!=Visibility.OCCLUDED||confidence.ordinal()<Confidence.HIGH.ordinal();}
    }
    public interface OcclusionOracle { boolean isDefinitelyOccluded(SectionSnapshot section,Camera camera); }

    /**
     * Renderer contract. Chunk diagnostics and rebuild callbacks are deliberately renderer-owned:
     * Vanilla and Sodium must each provide a version-pinned adapter rather than sharing unstable internals.
     */
    public interface RendererAdapter extends ChunkHealthWatchdog.Adapter {
        String rendererId();
        boolean supportsTerrainSnapshots();
        void onCullBoostReady(TerrainCullingEngine engine);
    }

    private record TemporalEntry(Decision decision,long geometryRevision,long frame) {}
    private static final class BvhNode {
        final Aabb bounds; final BvhNode left,right; final List<SectionSnapshot> leaves;
        BvhNode(Aabb b,BvhNode l,BvhNode r,List<SectionSnapshot> items){bounds=b;left=l;right=r;leaves=items;}
        boolean leaf(){return leaves!=null;}
    }

    private final CullBoostConfig config;
    private final SodiumCompatibility sodium;
    private final ForkJoinPool worker;
    private final Map<SectionId,SectionSnapshot> sections=new ConcurrentHashMap<>();
    private final Map<SectionId,TemporalEntry> temporal=new ConcurrentHashMap<>();
    private final Map<SectionId,Long> dirty=new ConcurrentHashMap<>();
    private final Map<Long,Set<SectionId>> vegetationGroups=new ConcurrentHashMap<>();
    private final Map<SectionId,Set<SectionId>> cavePortals=new ConcurrentHashMap<>();
    private final LongAdder tested=new LongAdder(),culled=new LongAdder(),uncertain=new LongAdder(),cacheHits=new LongAdder(),rebuilt=new LongAdder();
    private volatile BvhNode hierarchy;
    private volatile CompletableFuture<BvhNode> hierarchyBuild;
    private volatile double cullingStrength=.65,smoothedFrameMillis=16.6667;
    private volatile long lastAdaptNanos;
    private volatile boolean localEnabled=true;

    public TerrainCullingEngine() {
        this(new CullBoostConfig(java.nio.file.Path.of("cullboost.properties")),
                new SodiumCompatibility(false, "not detected"));
    }

    public TerrainCullingEngine(CullBoostConfig config,SodiumCompatibility sodium) {
        this.config=Objects.requireNonNull(config);
        this.sodium=Objects.requireNonNull(sodium);
        int available = Math.max(1, Runtime.getRuntime().availableProcessors());
        int requested = config.workerThreads <= 0 ? available : Math.min(config.workerThreads, available);
        int parallelism = Math.max(1, requested);
        this.worker = new ForkJoinPool(parallelism, pool -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName("CullBoost-worker-" + thread.getPoolIndex());
            thread.setDaemon(true);
            return thread;
        }, null, false);
        this.cullingStrength=config.initialCullingStrength;
    }

    public void setEnabled(boolean value){localEnabled=value;config.enabled=value;}
    public boolean isEnabled(){return localEnabled&&config.enabled;}
    public boolean isFeatureEnabled(CullBoostConfig.Feature feature){return isEnabled()&&sodium.isFeatureEnabled(config,feature);}
    public String compatibilitySummary(){return sodium.summary(config);}
    public double targetFrameTimeMillis(){return config.targetFrameTimeMs;}
    public void resetCullingStrength(double value){
        if(Double.isFinite(value))cullingStrength=Math.max(.05,Math.min(1.0,value));
    }

    /** Publish immutable section data from a renderer's chunk compiler. */
    public void publishSection(SectionSnapshot snapshot){
        sections.put(snapshot.id(),snapshot);dirty.remove(snapshot.id());
        if(snapshot.vegetationOnly()&&isFeatureEnabled(CullBoostConfig.Feature.VEGETATION_GROUPING)){
            vegetationGroups.computeIfAbsent(vegetationGroupKey(snapshot.id()),k->ConcurrentHashMap.newKeySet()).add(snapshot.id());
        }
    }
    /** Dirty a changed section and its six neighbors; invalidate temporal answers. */
    public void markSectionDirty(SectionId id,long revision){
        for(SectionId p:List.of(id,id.offset(0,1,0),id.offset(0,-1,0),id.offset(1,0,0),id.offset(-1,0,0),id.offset(0,0,1),id.offset(0,0,-1))){
            dirty.put(p,revision);temporal.remove(p);
        }
    }

    /** Build/replace a BVH asynchronously from a stable immutable copy. */
    public synchronized void rebuildHierarchyAsync(){
        if(!isFeatureEnabled(CullBoostConfig.Feature.HIERARCHICAL_TERRAIN_CULLING))return;
        if(hierarchyBuild!=null&&!hierarchyBuild.isDone())return;
        List<SectionSnapshot> copy=List.copyOf(sections.values());
        hierarchyBuild=CompletableFuture.supplyAsync(()->buildBvh(copy),worker).thenApply(tree->{hierarchy=tree;rebuilt.increment();return tree;});
    }
    public List<SectionSnapshot> queryHierarchy(Predicate<Aabb> frustumTest){
        if(!isFeatureEnabled(CullBoostConfig.Feature.HIERARCHICAL_TERRAIN_CULLING))return List.copyOf(sections.values());
        BvhNode root=hierarchy;if(root==null)return List.copyOf(sections.values());
        ArrayList<SectionSnapshot> found=new ArrayList<>();query(root,frustumTest,found);return List.copyOf(found);
    }
    private static void query(BvhNode n,Predicate<Aabb> test,List<SectionSnapshot> out){
        if(n==null||!test.test(n.bounds))return;
        if(n.leaf()){out.addAll(n.leaves);return;}query(n.left,test,out);query(n.right,test,out);
    }
    private static final class BvhBuildTask extends RecursiveTask<BvhNode> {
        private final List<SectionSnapshot> input;
        private BvhBuildTask(List<SectionSnapshot> input) { this.input = input; }

        @Override
        protected BvhNode compute() {
            if (input.isEmpty()) return null;
            Aabb bounds = input.get(0).bounds();
            for (int i = 1; i < input.size(); i++) bounds = bounds.union(input.get(i).bounds());
            if (input.size() <= 8) return new BvhNode(bounds, null, null, List.copyOf(input));

            double sx = bounds.maxX() - bounds.minX();
            double sy = bounds.maxY() - bounds.minY();
            double sz = bounds.maxZ() - bounds.minZ();
            int axis = sx >= sy && sx >= sz ? 0 : sy >= sz ? 1 : 2;
            ArrayList<SectionSnapshot> sorted = new ArrayList<>(input);
            sorted.sort(Comparator.comparingDouble(s -> axis == 0 ? s.bounds().centerX()
                    : axis == 1 ? s.bounds().centerY() : s.bounds().centerZ()));
            int mid = sorted.size() / 2;
            BvhBuildTask left = new BvhBuildTask(sorted.subList(0, mid));
            BvhBuildTask right = new BvhBuildTask(sorted.subList(mid, sorted.size()));
            left.fork();
            BvhNode rightNode = right.compute();
            BvhNode leftNode = left.join();
            return new BvhNode(bounds, leftNode, rightNode, null);
        }
    }

    private static BvhNode buildBvh(List<SectionSnapshot> input) {
        return new BvhBuildTask(input).invoke();
    }

    /** Reuse a result only when its geometry revision, feature ownership and frame age still match. */
    public Optional<Decision> temporalDecision(SectionSnapshot s,long frame,int maxAge){
        if(!isFeatureEnabled(CullBoostConfig.Feature.TEMPORAL_CULLING))return Optional.empty();
        TemporalEntry e=temporal.get(s.id());
        if(e==null||e.geometryRevision()!=s.geometryRevision()||frame-e.frame()>maxAge||frame<e.frame())return Optional.empty();
        cacheHits.increment();return Optional.of(new Decision(s.id(),e.decision().visibility(),e.decision().confidence(),"temporal reuse",frame,false));
    }
    public Decision evaluate(SectionSnapshot s,Camera camera,OcclusionOracle oracle){
        tested.increment();
        if(!isEnabled())return visible(s,camera,"CullBoost disabled");
        if(!isFeatureEnabled(CullBoostConfig.Feature.HIERARCHICAL_TERRAIN_CULLING))
            return visible(s,camera,sodium.delegates(CullBoostConfig.Feature.HIERARCHICAL_TERRAIN_CULLING,config)
                    ?"terrain graph culling delegated to Sodium":"hierarchical culling disabled");
        if(dirty.containsKey(s.id())){uncertain.increment();return visible(s,camera,"geometry dirty");}
        Decision cached=temporalDecision(s,camera.frame(),2).orElse(null);if(cached!=null)return cached;
        if(oracle==null){uncertain.increment();return visible(s,camera,"no renderer occlusion oracle");}
        // Camera motion influences cache policy, never independently hides terrain.
        boolean fastMotion=camera.speedSquared()>36.0;
        if(oracle.isDefinitelyOccluded(s,camera)&&cullingStrength>.05){
            Decision d=new Decision(s.id(),Visibility.OCCLUDED,Confidence.HIGH,fastMotion?"current-frame proof; prediction bypassed":"current-frame occlusion proof",camera.frame(),false);
            temporal.put(s.id(),new TemporalEntry(d,s.geometryRevision(),camera.frame()));culled.increment();return d;
        }
        Decision d=visible(s,camera,"not proven occluded");
        temporal.put(s.id(),new TemporalEntry(d,s.geometryRevision(),camera.frame()));return d;
    }
    private Decision visible(SectionSnapshot s,Camera c,String reason){return new Decision(s.id(),Visibility.VISIBLE,Confidence.CERTAIN,reason,c.frame(),false);}

    /** Disabled or Sodium-owned masks always fail open and allow traversal. */
    public boolean masksAllowTraversal(SectionSnapshot a,SectionSnapshot b,Direction face){
        return !isFeatureEnabled(CullBoostConfig.Feature.CHUNK_OCCLUSION_MASKS)||a.mask().mayConnect(b.mask(),face);
    }

    /** Vegetation-only sections are grouped into coarse 4x4 chunk buckets. */
    public List<Set<SectionId>> vegetationGroups(){
        if(!isFeatureEnabled(CullBoostConfig.Feature.VEGETATION_GROUPING))return List.of();
        return vegetationGroups.values().stream().map(Set::copyOf).toList();
    }
    private static long vegetationGroupKey(SectionId id){int x=Math.floorDiv(id.x(),4),z=Math.floorDiv(id.z(),4);return ((long)x<<32)^(z&0xffffffffL);}

    /** Cave graph edges must be supplied only after an adapter verifies a real portal. */
    public void connectCavePortal(SectionId a,SectionId b){
        if(!isFeatureEnabled(CullBoostConfig.Feature.CAVE_PORTAL_VISIBILITY))return;
        cavePortals.computeIfAbsent(a,k->ConcurrentHashMap.newKeySet()).add(b);
        cavePortals.computeIfAbsent(b,k->ConcurrentHashMap.newKeySet()).add(a);
    }
    public Set<SectionId> reachableCaveSections(SectionId start,int maxVisited){
        if(!isFeatureEnabled(CullBoostConfig.Feature.CAVE_PORTAL_VISIBILITY))return Set.of(start);
        Set<SectionId> seen=new HashSet<>();ArrayDeque<SectionId> q=new ArrayDeque<>();q.add(start);
        while(!q.isEmpty()&&seen.size()<maxVisited){SectionId p=q.removeFirst();if(!seen.add(p))continue;for(SectionId n:cavePortals.getOrDefault(p,Set.of()))if(!seen.contains(n))q.addLast(n);}
        return Set.copyOf(seen);
    }

    /** Frame-time feedback with smoothing and hysteresis to avoid oscillation. */
    public void updateFrameTiming(double frameMillis,double targetMillis){
        if(!isFeatureEnabled(CullBoostConfig.Feature.ADAPTIVE_CULLING))return;
        if(!Double.isFinite(frameMillis)||frameMillis<=0||!Double.isFinite(targetMillis)||targetMillis<=0)return;
        smoothedFrameMillis=smoothedFrameMillis*.9+frameMillis*.1;
        long now=System.nanoTime();if(now-lastAdaptNanos<250_000_000L)return;lastAdaptNanos=now;
        double error=(smoothedFrameMillis-targetMillis)/targetMillis;
        if(error>.12)cullingStrength=Math.min(1,cullingStrength+.08);
        else if(error<-.18)cullingStrength=Math.max(.15,cullingStrength-.025);
    }
    public double cullingStrength(){return cullingStrength;}
    public double smoothedFrameMillis(){return smoothedFrameMillis;}
    public ProfilerSnapshot profilerSnapshot(){return new ProfilerSnapshot(tested.sum(),culled.sum(),uncertain.sum(),cacheHits.sum(),rebuilt.sum(),sections.size(),dirty.size(),cullingStrength,smoothedFrameMillis);}
    public record ProfilerSnapshot(long tested,long culled,long uncertain,long temporalHits,long hierarchyBuilds,int sections,int dirtySections,double cullingStrength,double smoothedFrameMillis){}
    @Override public void close(){worker.shutdownNow();}
}
