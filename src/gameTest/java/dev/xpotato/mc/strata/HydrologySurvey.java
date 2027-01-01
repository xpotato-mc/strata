package dev.xpotato.mc.strata;

import java.util.concurrent.*;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class HydrologySurvey {
    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=1420)
    public static void sampleHydrology(GameTestHelper h) throws Exception {
        if("1".equals(System.getenv("STRATA_LAB"))) {
            var w=h.getLevel().getServer().getLevel(net.minecraft.resources.ResourceKey.create(
                    Registries.DIMENSION,ResourceLocation.parse("strata:river_lab_probe")));
            if(w==null)throw new AssertionError("missing probe dimension");
            var g=(RiverLab)w.getChunkSource().getGenerator();
            var state=w.getChunkSource().randomState();
            for(int cx:new int[]{-33,-32,-1,0,31,32}) {
                var chunk=w.getChunk(cx,-1);
                for(int i=0;i<256;i++) {
                    int x=cx*16+(i&15),z=-16+(i>>4);
                    var col=g.getBaseColumn(x,z,w,state);
                    for(var type:new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE,Heightmap.Types.OCEAN_FLOOR}) {
                        int y=g.getBaseHeight(x,z,type,w,state);
                        if(y!=chunk.getHeight(type,x&15,z&15)+1)throw new AssertionError("height "+x+","+z+" "+type+" "+y);
                        for(int j=y-2;j<=y;j++)if(col.getBlock(j)!=chunk.getBlockState(new net.minecraft.core.BlockPos(x,j,z)))
                            throw new AssertionError("column "+x+","+j+","+z);
                    }
                }
            }
            System.out.println("LAB17_OK 1536 columns");
            if(!"1".equals(System.getenv("STRATA_REGIONAL_BLOCKS"))) {h.succeed();return;}
        }
        if("1".equals(System.getenv("STRATA_STREAM_TEST"))) { StreamSectionTest.torrent(h);return; }
        if ("1".equals(System.getenv("STRATA_HYDROLOGY"))) {
            var level=h.getLevel();
            var reg=level.registryAccess();
            var preset=reg.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("strata:continents"));
            var g=(Continents)preset.overworld().orElseThrow().generator();
            var settings=g.generatorSettings();
            var noises=reg.registryOrThrow(Registries.NOISE).asLookup();
            var bounds=net.minecraft.world.level.LevelHeightAccessor.create(g.getMinY(),g.getGenDepth());
            boolean trace="1".equals(System.getenv("STRATA_RELIEF"));
            var jobs=new java.util.ArrayList<Future<Void>>();
            boolean regions="1".equals(System.getenv("STRATA_REGIONAL_BLOCKS"));
            try(var workers=Executors.newFixedThreadPool(regions || "1".equals(System.getenv("STRATA_ATLAS_BLOCKS"))?1:trace?6:4)) {
                var dir=Files.createDirectories(Path.of("hydrology"));
                long[] seeds={4993134318917478869L,3153243115628326228L,-5080052278462367133L,1331092576155797310L,42,-731,20270101L,
                        0L,Long.MIN_VALUE,7816374533892785021L,-3846172975890130645L};
                if("1".equals(System.getenv("STRATA_CURVES"))) {
                    seeds=java.util.Arrays.copyOf(seeds,seeds.length+1);
                    seeds[seeds.length-1]=98245673104321L;
                }
                if("1".equals(System.getenv("STRATA_REGIONAL_CLIMATE"))) {
                    seeds=java.util.Arrays.copyOf(seeds,seeds.length+1);
                    seeds[seeds.length-1]=7803732016140075732L;
                }
                for(long seed:seeds) {
                    jobs.add(workers.submit(()->{
                        var base=new NoiseBasedChunkGenerator(g.getBiomeSource(),settings);
                        var state=RandomState.create(settings.value(),noises,seed);
                        int sea=base.getSeaLevel()-1;
                        long start=System.nanoTime();
                        if(regions) {
                            var samples=AtlasClimate.cached(state.sampler());
                            var check=AtlasClimate.sample(state.sampler(),-4096,4096,65);
                            if(!java.util.Arrays.equals(check,samples.sample(-4096,4096,65)))
                                throw new AssertionError("climate pages");
                            AtlasBlockAudit.regional(seed,samples,
                                    sea,bounds,reg.registryOrThrow(Registries.BIOME));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_ATLAS_BLOCKS"))) {
                            var plan=WaterAtlas.create(257,sea,AtlasClimate.sample(state.sampler(),257));
                            AtlasBlockAudit.run(seed,plan,bounds,reg.registryOrThrow(Registries.BIOME));
                            return null;
                        }
                        boolean regional="1".equals(System.getenv("STRATA_REGIONAL_CLIMATE"));
                        if(regional || "1".equals(System.getenv("STRATA_ATLAS_CLIMATE"))) {
                            int width=regional?769:257;
                            var raw=AtlasClimate.sample(state.sampler(),width);
                            try(var out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(
                                    Files.newOutputStream(dir.resolve(seed+(regional?".climate15":".climate14")))))) {
                                out.writeInt(width);out.writeInt(sea);
                                for(var c:raw) {
                                    out.writeDouble(c.continent());out.writeDouble(c.erosion());out.writeInt(c.rain());
                                }
                            }
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_VALLEY_TRACE"))) {
                            var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                            var input=new DrainagePlan.Sample[129*129];
                            for(int i=0;i<input.length;i++) input[i]=grid.mesh().at(i).sample();
                            var plan=new ValleyNetwork(129,sea,input).solve(4);
                            var terrain=new ContinentalRelief(129,input,plan);
                            int worst=0,wx=0,wz=0;
                            for(String row:Files.readAllLines(dir.resolve(seed+".axis12"))) {
                                var r=row.split(" ");
                                int x=Integer.parseInt(r[0]),z=Integer.parseInt(r[1]);
                                int diff=Math.abs(terrain.height(x,z)-Integer.parseInt(r[2]));
                                if(diff>worst) {worst=diff;wx=x;wz=z;}
                            }
                            if(worst==0) return null;
                            boolean extra="1".equals(System.getenv("STRATA_VALLEY_EXPANDED"));
                            if(extra && worst<60) return null;
                            int radius=extra?96:32;
                            try(var out=Files.newBufferedWriter(dir.resolve(seed+(extra?".expanded13.csv":".trace13.csv")))) {
                                out.write("seed,x,z,raw,top,relief,ridge,coast,final,mesh,kind,wet,mask\n");
                                for(int dx=-radius;dx<=radius;dx+=4) for(int dz=-radius;dz<=radius;dz+=4) {
                                    int x=wx+dx,z=wz+dz;
                                    if(!terrain.contains(x,z)) continue;
                                    int bed=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                                    int top=base.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,bounds,state)-1;
                                    var tr=ContinentalSurface.trace(state.sampler(),x,z,bed,sea);
                                    var col=DrainageStartup.gradeColumn(base,state,bounds,sea,new OutletSurvey.Pos(x,z));
                                    if(col.floor()!=tr.surface().floor()) throw new AssertionError("height mismatch");
                                    out.write(seed+","+x+","+z+","+bed+","+top+","+tr.relief()+","+tr.ridge()+","+
                                            tr.coast()+","+col.floor()+","+terrain.height(x,z)+","+tr.surface().kind()+","+
                                            DrainageStartup.probe(base,state,bounds,sea,x,z).wet()+","+col.blocks()+"\n");
                                }
                            }
                            return null;
                        }
                        boolean band="1".equals(System.getenv("STRATA_VALLEY_BANDS"));
                        if(band || "1".equals(System.getenv("STRATA_VALLEY12"))) {
                            var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                            var input=new DrainagePlan.Sample[129*129];
                            for(int i=0;i<input.length;i++) input[i]=grid.mesh().at(i).sample();
                            var plan=new ValleyNetwork(129,sea,input).solve(4);
                            if(band) {
                                var heights=new java.util.HashMap<OutletSurvey.Pos,Integer>();
                                for(String row:Files.readAllLines(dir.resolve(seed+".axis12"))) {
                                    var r=row.split(" ");
                                    heights.put(new OutletSurvey.Pos(Integer.parseInt(r[0]),Integer.parseInt(r[1])),Integer.parseInt(r[2]));
                                }
                                for(int source:plan.springs()) {
                                    boolean submerged=false,dry=true;
                                    var strip=new java.util.LinkedHashSet<OutletSurvey.Pos>();
                                    for(int j=source;plan.points().get(j).next()>=0;j=plan.points().get(j).next()) {
                                        var a=plan.points().get(j);
                                        var b=plan.points().get(a.next());
                                        for(int k=0;k<=64;k++) {
                                            var pos=ValleyGrade.at(a,b,k);
                                            if(k%4==0) {
                                                if(heights.get(pos)<sea) submerged=true;
                                                else if(submerged) dry=false;
                                            }
                                            for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++)
                                                strip.add(new OutletSurvey.Pos(pos.x()+x,pos.z()+z));
                                        }
                                    }
                                    if(dry) recordColumns(dir.resolve(seed+"_"+source+".band12"),strip,base,state,bounds,sea);
                                }
                                return null;
                            }
                            var area=new java.util.LinkedHashSet<OutletSurvey.Pos>();
                            for(var a:plan.points().values()) if(a.next()>=0) {
                                var b=plan.points().get(a.next());
                                for(int k=0;k<=64;k+=4) area.add(new OutletSurvey.Pos(
                                        a.x()+(b.x()-a.x())*k/64,a.z()+(b.z()-a.z())*k/64));
                            }
                            recordColumns(dir.resolve(seed+".axis12"),area,base,state,bounds,sea);
                            return null;
                        }
                        boolean wide="1".equals(System.getenv("STRATA_WIDE"));
                        if(wide || "1".equals(System.getenv("STRATA_RAPIDS"))) {
                            int radius=wide?12:3;
                            var plan=DrainageSnapshot.load(dir.resolve(seed+".cache9"),seed,45,sea).orElseThrow();
                            for(int i:GradePreview.eligible(plan)) {
                                var v=plan.nodes().get(i);
                                var b=plan.nodes().get(v.next());
                                int dx=b.x()-v.x(),dz=b.z()-v.z();
                                var area=new java.util.LinkedHashSet<OutletSurvey.Pos>();
                                for(int k=-2;k<=66;k++) for(int offset=-radius;offset<=radius;offset++)
                                    area.add(new OutletSurvey.Pos(v.x()+(dx*k+dz*offset)/64,v.z()+(dz*k-dx*offset)/64));
                                recordColumns(dir.resolve(seed+"_"+i+(wide?".reach11":".reach10")),area,base,state,bounds,sea);
                            }
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_SLOPE_FACES"))) {
                            SlopeSurvey.replay(dir,seed,sea,(path,heights)->{
                                var area=new java.util.LinkedHashSet<OutletSurvey.Pos>();
                                for(var n:path.line()) for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++)
                                    area.add(new OutletSurvey.Pos(n.p().x()+x,n.p().z()+z));
                                recordColumns(dir.resolve(seed+"_"+path.start()+".faces10"),area,base,state,bounds,sea);
                                System.out.println("MASK10 "+seed+" "+path.start()+" "+area.size());
                            });
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_SLOPE"))) {
                            SlopeSurvey.run(dir,seed,sea,(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z),null);
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_CHECK_JOIN"))) {
                            JoinAudit.audit(dir,seed,(f,link)->checkJoin(dir,seed,base,state,bounds,sea,link));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_JOIN"))) {
                            JoinAudit.run(dir,seed,(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_BANKS"))) {
                            collectBanks(dir,seed,base,state,bounds,sea);
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_GAPS"))) {
                            BasinChecks.gaps(dir.resolve(seed+".grid"),
                                    (x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_SHORE"))) {
                            BasinChecks.shoreline(dir.resolve(seed+".grid"),
                                    (x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                            return null;
                        }
                        if("1".equals(System.getenv("STRATA_PASSES"))) {
                            var audit=new ReliefAudit(dir.resolve(seed+".grid"));
                            audit.checkPasses((x,z)->{
                                var sample=DrainageStartup.probe(base,state,bounds,sea,x,z);
                                int raw=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                                boolean ridge=Landform.single(state.sampler(),x,z).coast()>-.10 &&
                                        ContinentalSurface.at(state.sampler(),x,z,raw,sea).kind()==Landform.Kind.RIDGE;
                                return new ReliefAudit.Probe(sample,raw,ridge);
                            });
                            return null;
                        }
                        if(trace) {
                            var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                            var mesh=grid.mesh();
                            var climate=state.sampler();
                            try(var out=Files.newBufferedWriter(dir.resolve(seed+".relief"))) {
                                for(int i=0;i<mesh.size();i++) {
                                    var v=mesh.at(i);
                                    int x=v.x(),z=v.z();
                                    int raw=base.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,bounds,state)-1;
                                    var r=ContinentalSurface.trace(climate,x,z,raw,sea);
                                    if(r.surface().floor()!=v.sample().ground()) throw new AssertionError("grid mismatch "+seed+" @ "+i);
                                    var p=Landform.single(climate,x,z);
                                    out.write(x+" "+z+" "+raw+" "+r.relief()+" "+r.ridge()+" "+r.coast()+" "+r.surface().floor()
                                            +" "+p.coast()+" "+p.erosion()+" "+p.valley()+" "+r.surface().kind()+"\n");
                                }
                            }
                            System.out.println("RELIEF "+seed+" points="+mesh.size()+" ms="+(System.nanoTime()-start)/1000000);
                            return null;
                        }
                        if(!"1".equals(System.getenv("STRATA_REUSE_GRID"))) for(int step:new int[]{64,256,1024}) {
                            int inner=step==64?-1:step==256?4096:8192;
                            int radius=step==64?4096:32*step;
                            int width=radius*2/step+1;
                            var file=dir.resolve(seed+(step==64?".grid":"."+step+".ring"));
                            try(var out=Files.newBufferedWriter(file)) {
                                out.write(width+" "+width+" "+step+" "+sea+"\n");
                                for(int z=-radius;z<=radius;z+=step) for(int x=-radius;x<=radius;x+=step) {
                                    if(Math.max(Math.abs(x),Math.abs(z))<=inner) {
                                        out.write("- 0 0\n");
                                        continue;
                                    }
                                    var sample=DrainageStartup.probe(base,state,bounds,sea,x,z);
                                    out.write(sample.ground()+" "+sample.runoff()+" "+(sample.marine()?2:sample.wet()?1:0)+"\n");
                                }
                            }
                        }
                        var grid=DrainageAtlas.read(dir.resolve(seed+".grid"));
                        var mesh=grid.mesh();
                        var survey=new OutletSurvey(mesh,sea,(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z),12000);
                        var routes=survey.collect(DrainagePlan.continents(mesh,sea),grid.width()*grid.width());
                        try(var out=Files.newBufferedWriter(dir.resolve(seed+".detail"))) {
                            for(var entry:survey.samples.entrySet()) {
                                var p=entry.getKey();
                                var s=entry.getValue();
                                out.write(p.x()+" "+p.z()+" "+s.ground()+" "+(s.wet()?(s.marine()?2:1):0)+"\n");
                            }
                        }
                        BasinChecks.gaps(dir.resolve(seed+".grid"),(x,z)->DrainageStartup.probe(base,state,bounds,sea,x,z));
                        System.out.println("OUTLET "+seed+" samples="+survey.samples.size()+" routes="+routes.size()
                                +" groups="+survey.groups+" noTarget="+survey.unreachable+" tried="+survey.attempted+" marine="+routes.stream().filter(OutletSurvey.Route::ocean).count()+" ms="+(System.nanoTime()-start)/1000000);
                        return null;
                    }));
                }
                for(var job:jobs) job.get();
                if(regions && "1".equals(System.getenv("STRATA_GORGES"))) {FallTest.replay(h);return;}
            }
        }
        h.succeed();
    }

    // Read the continental solid geometry before the old channel pass. Ignore
    // fluids as occupancy. Post-noise carvers and structures are not in this pass.
    static void collectBanks(Path dir,long seed,NoiseBasedChunkGenerator base,RandomState state,
                             net.minecraft.world.level.LevelHeightAccessor bounds,int sea) throws Exception {
        var sites=new java.util.LinkedHashSet<String>();
        for(var row:Files.readAllLines(Path.of("../../docs/hydrology-v8/sources.csv"))) {
            var a=row.split(",");
            if(a[0].equals(Long.toString(seed)) && a[3].equals("false")) sites.add(a[5]+","+a[6]+","+a[7]);
        }
        for(String site:sites) {
            var a=site.split(",");
            int cx=Integer.parseInt(a[0]),cz=Integer.parseInt(a[1]),stage=Integer.parseInt(a[2]);
            int radius=48,low=sea-16;
            var path=dir.resolve(seed+"_"+cx+"_"+cz+".bank8");
            var tmp=path.resolveSibling(path.getFileName()+".tmp");
            try(var out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(tmp)))) {
                for(int v:new int[]{cx,cz,stage,radius,low}) out.writeInt(v);
                for(int z=cz-radius;z<=cz+radius;z++) for(int x=cx-radius;x<=cx+radius;x++) {
                    var col=base.getBaseColumn(x,z,bounds,state);
                    int top=bounds.getMaxBuildHeight()-1;
                    while(top>=bounds.getMinBuildHeight() && col.getBlock(top).isAir()) top--;
                    int bed=top;
                    while(bed>=bounds.getMinBuildHeight() && !col.getBlock(bed).blocksMotion()) bed--;
                    var shape=ContinentalSurface.at(state.sampler(),x,z,bed,sea);
                    if(shape.channel()) throw new AssertionError("legacy river");
                    if(shape.kind()!=Landform.Kind.BASE) Continents.shapeColumn(shape,bed,top,bounds,col::setBlock);
                    long solid=0;
                    for(int h=0;h<64;h++) if(col.getBlock(low+h).blocksMotion()) solid|=1L<<h;
                    out.writeInt(shape.floor());
                    out.writeLong(solid);
                }
            }
            Files.move(tmp,path,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            System.out.println("BANK8 "+path);
        }
    }

    // Compare the changed faces against the actual pre-carver noise column.
    // Record the collar too, so breaches can be replayed without game classes.
    static void checkJoin(Path dir,long seed,NoiseBasedChunkGenerator base,RandomState state,
                          net.minecraft.world.level.LevelHeightAccessor bounds,int sea,FreeJoin.Link link) throws Exception {
        var domain=new java.util.LinkedHashSet<OutletSurvey.Pos>();
        for(var p:link.line()) for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++)
            if(Math.abs(i)+Math.abs(j)<=3) domain.add(new OutletSurvey.Pos(p.x()+i,p.z()+j));
        try(var out=Files.newBufferedWriter(dir.resolve(seed+"_"+link.start()+".faces9"))) {
            for(var p:domain) {
                var c=DrainageStartup.faces(base,state,bounds,sea,p);
                out.write(p.x()+" "+p.z()+" "+c.bed()+" "+c.mask()+"\n");
            }
        }
        System.out.println("FACES "+seed+" "+link.start()+" "+domain.size());
    }

    static void recordColumns(Path file,java.util.Set<OutletSurvey.Pos> area,NoiseBasedChunkGenerator base,
                              RandomState state,net.minecraft.world.level.LevelHeightAccessor bounds,int sea) throws Exception {
        try(var out=Files.newBufferedWriter(file)) {
            for(var pos:area) {
                var column=DrainageStartup.gradeColumn(base,state,bounds,sea,pos);
                out.write(pos.x()+" "+pos.z()+" "+column.floor()+" "+column.blocks()+"\n");
            }
        }
    }
}
