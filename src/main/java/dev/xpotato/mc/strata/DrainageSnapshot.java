package dev.xpotato.mc.strata;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** A replaceable, world-local cache of the fixed, origin-centred survey.
 * Bump FORMAT when either the grid or the generator contract changes. */
record DrainageSnapshot(long seed,int layout,int sea,List<Node> nodes,List<OutletSurvey.Route> routes) {
    private static final int FORMAT=0x53540603;
    private static final int MAX=16*1024*1024;
    record Node(int x,int z,int floor,int y,int next,int basin,int lake,int runoff,int flags) {}
    static DrainageSnapshot capture(long seed,int layout,int sea,DrainageMesh mesh,
            DrainagePlan.Result plan,List<OutletSurvey.Route> routes) {
        var grades=ChannelProfile.solve(mesh,plan,sea);
        var nodes=new ArrayList<Node>();
        for(int i=0;i<mesh.size();i++) {
            var p=mesh.at(i);
            var c=plan.cells().get(i);
            var g=grades.get(i);
            int flags=(c.river()?1:0)|(c.ocean()?2:0)|(g.allowed()?4:0)|(p.sample().wet()?8:0)
                    |(c.end().ordinal()<<4);
            nodes.add(new Node(p.x(),p.z(),c.ground(),g.y(),c.next(),c.basin(),c.lake(),c.runoff(),flags));
        }
        return new DrainageSnapshot(seed,layout,sea,List.copyOf(nodes),List.copyOf(routes));
    }
    static DrainageSnapshot plan(long seed,int layout,int sea,OutletSurvey.Terrain terrain) {
        return plan(seed,layout,sea,terrain,null);
    }
    static DrainageSnapshot plan(long seed,int layout,int sea,OutletSurvey.Terrain terrain,FreeJoin.Columns columns) {
        DrainageMesh mesh=null;
        for(int step:new int[]{64,256,1024}) {
            int inner=step==64?-1:step==256?4096:8192;
            int radius=step==64?4096:32*step;
            int width=radius*2/step+1;
            var samples=new DrainagePlan.Sample[width*width];
            int index=0;
            for(int z=-radius;z<=radius;z+=step) for(int x=-radius;x<=radius;x+=step) {
                if(Math.max(Math.abs(x),Math.abs(z))>inner) samples[index]=terrain.sample(x,z);
                index++;
            }
            if(mesh==null) mesh=new DrainageMesh(width,step,samples);
            else mesh.surround(width,step,samples);
        }
        // Reuse coarse and first-pass measurements without making path
        // choice depend on cache hits. Each pass counts its own visited sites.
        var memory=new HashMap<OutletSurvey.Pos,DrainagePlan.Sample>();
        for(int i=0;i<mesh.size();i++) {
            var v=mesh.at(i);
            memory.put(new OutletSurvey.Pos(v.x(),v.z()),v.sample());
        }
        OutletSurvey.Terrain shared=(x,z)->memory.computeIfAbsent(new OutletSurvey.Pos(x,z),p->terrain.sample(x,z));
        var survey=new OutletSurvey(mesh,sea,shared,12000);
        var routes=survey.collect(DrainagePlan.continents(mesh,sea),129*129);
        mesh.connect(routes,true,true);
        var base=DrainagePlan.integrated(mesh,sea);
        var gaps=new OutletSurvey(mesh,sea,shared,OutletRepair.LIMIT).gaps(base,routes);
        var result=OutletRepair.select(mesh,sea,base,gaps);
        var all=new ArrayList<>(routes);
        all.addAll(result.accepted());
        if(columns!=null) {
            var trial=new FreeJoin(result,sea,shared).plan(FreeJoin.starts(base,129*129),columns,all);
            all.addAll(trial.routes());
            return capture(seed,layout,sea,trial.mesh(),trial.plan(),List.copyOf(all));
        }
        return capture(seed,layout,sea,result.mesh(),result.plan(),List.copyOf(all));
    }
    static DrainageSnapshot open(Path path,long seed,int layout,int sea,
            java.util.function.Supplier<DrainageSnapshot> generate) throws IOException {
        var saved=load(path,seed,layout,sea);
        if(saved.isPresent()) return saved.get();
        var value=generate.get();
        if(value.seed()!=seed || value.layout()!=layout || value.sea()!=sea) throw new IOException("invalid survey key");
        if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
        value.save(path);
        return value;
    }
    void save(Path path) throws IOException {
        var bytes=new ByteArrayOutputStream();
        var out=new DataOutputStream(bytes);
        out.writeInt(FORMAT); out.writeLong(seed); out.writeInt(layout); out.writeInt(sea);
        out.writeInt(nodes.size());
        for(var v:nodes) {
            out.writeInt(v.x); out.writeInt(v.z); out.writeInt(v.floor); out.writeInt(v.y);
            out.writeInt(v.next); out.writeInt(v.basin); out.writeInt(v.lake); out.writeInt(v.runoff);
            out.writeByte(v.flags);
        }
        out.writeInt(routes.size());
        for(var r:routes) {
            out.writeInt(r.from()); out.writeInt(r.to()); out.writeBoolean(r.ocean());
            out.writeInt(r.path().size());
            for(var p:r.path()) { out.writeInt(p.x());out.writeInt(p.z()); }
        }
        var crc=new CRC32();
        crc.update(bytes.toByteArray());
        out.writeLong(crc.getValue());
        if(bytes.size()>MAX) throw new IOException("survey cache too large");
        Files.createDirectories(path.getParent());
        var temp=Files.createTempFile(path.getParent(),"drainage-",".tmp");
        try {
            Files.write(temp,bytes.toByteArray());
            try {
                Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch(AtomicMoveNotSupportedException ex) {
                Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temp); }
    }
    static Optional<DrainageSnapshot> load(Path path,long seed,int layout,int sea) throws IOException {
        if(!Files.isRegularFile(path) || Files.size(path)>MAX) return Optional.empty();
        var bytes=Files.readAllBytes(path);
        if(bytes.length<36) return Optional.empty();
        var crc=new CRC32(); crc.update(bytes,0,bytes.length-8);
        var in=new DataInputStream(new ByteArrayInputStream(bytes));
        if(in.readInt()!=FORMAT || in.readLong()!=seed || in.readInt()!=layout || in.readInt()!=sea
                || java.nio.ByteBuffer.wrap(bytes,bytes.length-8,8).getLong()!=crc.getValue()) return Optional.empty();
        int n=in.readInt();
        if(n<1 || n>(in.available()-12)/33) return Optional.empty();
        var nodes=new ArrayList<Node>(n);
        for(int i=0;i<n;i++) {
            var v=new Node(in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt(),
                    in.readInt(),in.readInt(),in.readUnsignedByte());
            if(v.next>=n || v.next< -1 || v.next==i || v.lake>=n || v.lake< -1 || v.basin<0 || v.basin>=n)
                return Optional.empty();
            nodes.add(v);
        }
        int count=in.readInt();
        if(count<0 || count>n) return Optional.empty();
        var routes=new ArrayList<OutletSurvey.Route>();
        for(int i=0;i<count;i++) {
            if(in.available()<21) return Optional.empty();
            int a=in.readInt(),b=in.readInt();
            boolean water=in.readBoolean();
            int length=in.readInt();
            if(a<0 || a>=n || b<0 || b>=n || length<2 || length>(in.available()-8)/8) return Optional.empty();
            var line=new ArrayList<OutletSurvey.Pos>();
            for(int k=0;k<length;k++) line.add(new OutletSurvey.Pos(in.readInt(),in.readInt()));
            routes.add(new OutletSurvey.Route(a,b,water,List.copyOf(line)));
        }
        if(in.available()!=8) return Optional.empty();
        return Optional.of(new DrainageSnapshot(seed,layout,sea,List.copyOf(nodes),List.copyOf(routes)));
    }
}
