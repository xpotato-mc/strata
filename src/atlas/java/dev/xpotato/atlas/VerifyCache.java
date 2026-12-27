package dev.xpotato.atlas;

import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static dev.xpotato.atlas.FlowTile.BLOCKS;
import static dev.xpotato.atlas.SiteProfile.Spring.*;

public final class VerifyCache {
    private static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    private static TileCache.Ticket get(TileCache cache,int x,int z) {
        return cache.request(x,z).orElseThrow();
    }
    private static void gate(CountDownLatch latch) {
        try { check(latch.await(10,TimeUnit.SECONDS)); }
        catch(InterruptedException e) { throw new CancellationException(); }
    }
    private static void concurrency(FlowTile fixture) throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var count=new AtomicInteger();
        Thread caller=Thread.currentThread();
        try(var cache=new TileCache(2,2,1,(x,z)->{
            check(Thread.currentThread()!=caller);
            count.incrementAndGet();
            entered.countDown(); gate(release);
            return fixture;
        })) {
            var first=get(cache,-1,-1);
            gate(entered);
            check(first.poll()==null);
            try(var threads=Executors.newFixedThreadPool(4)) {
                List<Future<TileCache.Ticket>> tasks=new ArrayList<>();
                for(int i=0;i<64;i++) tasks.add(threads.submit(()->get(cache,-BLOCKS,-BLOCKS)));
                for(var task:tasks) check(task.get(5,TimeUnit.SECONDS)==first);
            }
            var second=get(cache,0,0);
            check(second!=first && cache.request(0,-1).isEmpty());
            check(cache.stats().shared()==64 && cache.stats().busy()==1);
            release.countDown();
            check(first.await()==fixture && second.await()==fixture && count.get()==2);
            check(get(cache,-1,-1)==first);
            get(cache,BLOCKS,0).await();
            check(cache.stats().evictions()==1 && cache.stats().resident()==2);
            check(get(cache,-1,-1)==first && get(cache,0,0)!=second);
        }
    }
    private static void lifecycle(FlowTile fixture) throws Exception {
        var entered=new CountDownLatch(1);
        var stop=new CountDownLatch(1);
        var exited=new CountDownLatch(1);
        var cache=new TileCache(2,2,1,(x,z)->{
            try { entered.countDown(); gate(stop); return fixture; }
            finally { exited.countDown(); }
        });
        var a=get(cache,0,0);
        gate(entered);
        var b=get(cache,-1,0);
        cache.close(); cache.close(); gate(exited);
        for(var t:List.of(a,b)) {
            try { t.poll(); throw new AssertionError(); } catch(CancellationException expected) {}
        }
        check(cache.stats().pending()==0 && cache.stats().resident()==0);
        try { get(cache,0,0); throw new AssertionError(); } catch(IllegalStateException expected) {}
        var attempts=new AtomicInteger();
        try(var retry=new TileCache(1,1,1,(x,z)->{
            if(attempts.incrementAndGet()==1) throw new IllegalArgumentException();
            return fixture;
        })) {
            try { get(retry,0,0).await(); throw new AssertionError(); }
            catch(ExecutionException e) { check(e.getCause() instanceof IllegalArgumentException); }
            check(get(retry,0,0).await()==fixture);
        }
    }
    private static void geology() throws IOException {
        Path file=Files.createTempFile("strata-",".tsv");
        try {
            Files.writeString(file,"\ufeffseed=42\n-64\t0\t82.5\t1\t0\n\n");
            var snapshot=GeologySamples.read(file,42);
            check(snapshot.at(0,40,0).isEmpty());
            check(snapshot.at(-64,40,0).orElseThrow().equals(new SiteProfile.Strata(82.5,true,false)));
            try { GeologySamples.read(file,0); throw new AssertionError(); } catch(IOException expected) {}
        } finally { Files.deleteIfExists(file); }
        var terrain=new Relief(42);
        check(SiteProfile.inspect(terrain,SiteProfile.Geology.UNKNOWN,0,0,0,2).spring()==UNKNOWN);
        check(SiteProfile.inspect(terrain,(x,y,z)->Optional.of(new SiteProfile.Strata(y,true,true)),0,0,0,2).spring()==SUPPORTED);
        check(SiteProfile.inspect(terrain,(x,y,z)->Optional.of(new SiteProfile.Strata(y-1,true,true)),0,0,0,2).spring()==UNSUPPORTED);
        check(SiteProfile.inspect(terrain,(x,y,z)->{throw new AssertionError();},-6784,-9152,7,1).maxGrade()>0);
    }
    public static void main(String[] args) throws Exception {
        var fixture=new FlowTile(42,0,0);
        concurrency(fixture); lifecycle(fixture); geology();
        try(var cache=new TileCache(42,2,4,2)) {
            var a=get(cache,0,0);
            var b=get(cache,-1,0);
            var c=get(cache,0,-1);
            var d=get(cache,-1,-1);
            for(var ticket:List.of(a,b,c,d)) check(ticket.await().node(0,0)==fixture.node(0,0));
            check(cache.stats().evictions()==2);
            FlowTile fresh=get(cache,0,0).await();
            for(int z=0;z<=BLOCKS;z+=64) for(int x=0;x<=BLOCKS;x+=64)
                check(fresh.node(x,z)==fixture.node(x,z));
        }
        try(var other=new TileCache(-731)) {
            check(get(other,0,0).await().node(0,0)!=fixture.node(0,0));
        }
        try(var cache=new TileCache(42)) {
            var first=get(cache,0,0);
            first.await();
            long[] ns=new long[50000];
            for(int k=-10000;k<ns.length;k++) {
                long start=System.nanoTime();
                var tile=get(cache,k&8191,(k*57)&8191).poll();
                long elapsed=System.nanoTime()-start;
                check(tile==first.poll());
                if(k>=0) ns[k]=elapsed;
            }
            Arrays.sort(ns);
            check(cache.stats().misses()==1 && cache.stats().hits()==60000);
            System.out.println("PASS cache hot path p50 "+ns[24999]+" ns p95 "+ns[47499]+" ns "+cache.stats());
        }
    }
}
