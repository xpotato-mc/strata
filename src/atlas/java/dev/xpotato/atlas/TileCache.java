package dev.xpotato.atlas;

import java.util.*;
import java.util.concurrent.*;
import static dev.xpotato.atlas.FlowTile.BLOCKS;

/** One owner per dimension, seed and generator revision. No external executors or callbacks. */
final class TileCache implements AutoCloseable {
    private record Key(int x,int z) {}
    record Stats(int resident,int pending,long hits,long shared,long misses,long busy,long evictions) {}
    static final class Ticket {
        private final CompletableFuture<FlowTile> result=new CompletableFuture<>();
        // null means pending. A failed or cancelled job is never interpreted as dry terrain.
        FlowTile poll() { return result.getNow(null); }
        FlowTile await() throws InterruptedException,ExecutionException { return result.get(); }
    }
    interface Builder { FlowTile build(int x,int z); }

    private final int capacity,limit;
    private final Map<Key,Ticket> ready=new LinkedHashMap<>(16,.75f,true);
    private final Map<Key,Ticket> pending=new HashMap<>();
    private final ThreadPoolExecutor pool;
    private final Builder builder;
    private boolean closed;
    private long hits,shared,misses,busy,evictions;

    TileCache(long seed) { this(seed,16,8,1); }
    TileCache(long seed,int capacity,int limit,int workers) {
        this(capacity,limit,workers,production(seed));
    }
    private static Builder production(long seed) {
        var scratch=ThreadLocal.withInitial(FlowTile.Workspace::new);
        return (x,z)->new FlowTile(seed,x,z,scratch.get());
    }
    TileCache(int capacity,int limit,int workers,Builder builder) {
        if(capacity<1 || capacity>128 || workers<1 || workers>2 || limit<workers || limit>32)
            throw new IllegalArgumentException("tile budget");
        this.capacity=capacity;
        this.limit=limit;
        this.builder=Objects.requireNonNull(builder);
        pool=new ThreadPoolExecutor(workers,workers,30,TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(limit),Thread.ofPlatform().daemon().name("strata-flow-",0).factory(),
                new ThreadPoolExecutor.AbortPolicy());
        pool.allowCoreThreadTimeOut(true);
    }

    // Empty means admission refused; retry later. Never wait or calculate inline.
    synchronized Optional<Ticket> request(int blockX,int blockZ) {
        if(closed) throw new IllegalStateException("closed");
        if(Math.abs((long)blockX)>30_000_000 || Math.abs((long)blockZ)>30_000_000)
            throw new IllegalArgumentException("world bounds");
        Key key=new Key(Math.floorDiv(blockX,BLOCKS),Math.floorDiv(blockZ,BLOCKS));
        Ticket found=ready.get(key);
        if(found!=null) { hits++; return Optional.of(found); }
        found=pending.get(key);
        if(found!=null) { shared++; return Optional.of(found); }
        if(pending.size()>=limit) { busy++; return Optional.empty(); }
        Ticket job=new Ticket();
        pending.put(key,job);
        try {
            pool.execute(()->run(key,job));
        } catch(RuntimeException | Error e) {
            pending.remove(key);
            throw e;
        }
        misses++;
        return Optional.of(job);
    }

    private void run(Key key,Ticket job) {
        try {
            if(job.result.isCancelled()) return;
            FlowTile tile=Objects.requireNonNull(builder.build(key.x,key.z));
            synchronized(this) {
                if(closed) return;
                if(ready.size()>=capacity) {
                    ready.remove(ready.keySet().iterator().next());
                    evictions++;
                }
                ready.put(key,job);
                pending.remove(key);
                job.result.complete(tile);
            }
        } catch(Throwable t) {
            synchronized(this) {
                pending.remove(key);
                job.result.completeExceptionally(t);
            }
            if(t instanceof Error e) throw e;
        }
    }
    synchronized Stats stats() {
        return new Stats(ready.size(),pending.size(),hits,shared,misses,busy,evictions);
    }
    @Override public synchronized void close() {
        if(closed) return;
        closed=true;
        for(Ticket job:pending.values()) job.result.cancel(false);
        pending.clear();
        ready.clear();
        pool.shutdownNow();
    }
}
