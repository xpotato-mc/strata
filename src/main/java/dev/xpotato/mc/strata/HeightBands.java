package dev.xpotato.mc.strata;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;

// HeightLab 20. Keep the climate and noise band separate from build limits.
public abstract class HeightBands extends NoiseBasedChunkGenerator {
 static final boolean SHARE=!Boolean.getBoolean("strata.height.noSharing");
 final boolean tall;
 HeightBands(BiomeSource source,Holder<NoiseGeneratorSettings> settings,boolean tall){
  super(source,settings);this.tall=tall;
  if(tall && settings.kind()==Holder.Kind.DIRECT)NoisePairs.register(settings.value());
 }
 public static boolean enabled(Object g){return g instanceof HeightBands b && b.tall;}
 final net.minecraft.world.level.NoiseColumn extend(net.minecraft.world.level.NoiseColumn raw,net.minecraft.world.level.LevelHeightAccessor h){
  if(!tall||h.getMinBuildHeight()!=-1024||h.getMaxBuildHeight()!=1024)return raw;
  var a=new BlockState[2048];
  java.util.Arrays.fill(a,Blocks.AIR.defaultBlockState());
  java.util.Arrays.fill(a,1,928,Blocks.DEEPSLATE.defaultBlockState());
  a[0]=Blocks.BEDROCK.defaultBlockState();
  for(int y=-96;y<320;y++)a[y+1024]=raw.getBlock(y);
  return new net.minecraft.world.level.NoiseColumn(-1024,a);
 }
 public static void initialize(net.minecraft.world.level.LevelHeightAccessor h,net.minecraft.core.Registry<Biome> registry, LevelChunkSection[] a){
  if(!SHARE||!(h instanceof net.minecraft.server.level.ServerLevel w)||w.getMinBuildHeight()!=-1024||w.getMaxBuildHeight()!=1024
     ||w.getChunkSource()==null||!(w.getChunkSource().getGenerator() instanceof HeightBands r)||!r.tall)return;
  prepare(registry,a);
 }
 static void prepare(net.minecraft.core.Registry<Biome> registry,LevelChunkSection[] a){
  for(var section:a)if(section!=null)return;
  var initial=new LevelChunkSection(registry).getBiomes();
  var bottom=new Shared(initial);
  var top=new Shared(initial);
  for(int i=0;i<a.length;i++)if(i<=56||i>=85)a[i]=new Uniform(false,i<=56?bottom:top);
 }
 // Only the resolver receives the same Y-clamped value in each of these bands.
 // Retain vanilla's cached NoiseChunk sampler and structure handling.
 public static final class Shared implements PalettedContainerRO<Holder<Biome>> {
  private volatile PalettedContainerRO<Holder<Biome>> src;
  private volatile boolean active,ready;
  private volatile byte[] airBytes,stoneBytes;
  private volatile Extra extra;
  private record Extra(BlockState state,byte[] data){}
  void fill(BiomeResolver r,Climate.Sampler sampler,int x,int y,int z){
   if(ready)return;
   synchronized(this){
    if(ready)return;
    var section=new LevelChunkSection(Uniform.AIR,src);
    section.fillBiomesFromNoise(r,sampler,x,y,z);
    src=section.getBiomes();
    ready=true;
   }
  }
  Shared(PalettedContainerRO<Holder<Biome>> src){this.src=src;}
  public Holder<Biome> get(int x,int y,int z){return src.get(x,y,z);}
  public void getAll(java.util.function.Consumer<Holder<Biome>> out){src.getAll(out);}
  public boolean maybeHas(java.util.function.Predicate<Holder<Biome>> test){return src.maybeHas(test);}
  public int getSerializedSize(){return src.getSerializedSize();}
  public void count(PalettedContainer.CountConsumer<Holder<Biome>> f){src.count(f);}
  public PalettedContainer<Holder<Biome>> recreate(){return src.recreate();}
  public synchronized void write(net.minecraft.network.FriendlyByteBuf buf){src.write(buf);}
  public synchronized PackedData<Holder<Biome>> pack(net.minecraft.core.IdMap<Holder<Biome>> ids, PalettedContainer.Strategy strategy){return src.pack(ids,strategy);}
 }
 @Override public java.util.concurrent.CompletableFuture<ChunkAccess> createBiomes(RandomState state,
    net.minecraft.world.level.levelgen.blending.Blender blender,StructureManager structures,ChunkAccess c){
  if(!tall || !(getBiomeSource() instanceof TropicalShelf)
      || c.getMinBuildHeight()!=-1024 || c.getMaxBuildHeight()!=1024
      || blender!=net.minecraft.world.level.levelgen.blending.Blender.empty()
      || c.getBelowZeroRetrogen()!=null)
   return super.createBiomes(state,blender,structures,c);
  var a=c.getSections();
  if(!(a[0].getBiomes() instanceof Shared low)||!(a[a.length-1].getBiomes() instanceof Shared high)
     ||low==high||low.ready||high.ready)return super.createBiomes(state,blender,structures,c);
  int lo=c.getSectionIndex(-128),hi=c.getSectionIndex(336);
  for(int i=0;i<a.length;i++)if((i<=lo||i>=hi)&&(!(a[i] instanceof Uniform u)
      ||u.detached!=null||u.getBiomes()!=(i<=lo?low:high)))return super.createBiomes(state,blender,structures,c);
  low.active=high.active=true;
  try{
   return super.createBiomes(state,blender,structures,c).whenComplete((result,error)->{
    low.active=high.active=false;
   });
  }catch(RuntimeException|Error ex){low.active=high.active=false;throw ex;}
 }
 public static boolean reusableBiome(Object obj){return obj instanceof Shared s && s.ready && !s.active;}
 public static BlockState pristine(LevelChunkSection section){
  if(!(section instanceof Uniform u)||u.detached!=null)return null;
  return u.original();
 }
 // No mutable handle to a prototype escapes. Public access to the palette detaches.
 static final class Uniform extends LevelChunkSection {
  private static PalettedContainer<BlockState> template(BlockState s){
   return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,s,PalettedContainer.Strategy.SECTION_STATES);
  }
  private static final PalettedContainer<BlockState> STONE=template(Blocks.DEEPSLATE.defaultBlockState());
  private static final PalettedContainer<BlockState> AIR=template(Blocks.AIR.defaultBlockState());
  Uniform(BlockState b,PalettedContainerRO<Holder<Biome>> biomes){super(palette(b),biomes);}
  private volatile LevelChunkSection detached;
  Uniform(boolean solid,PalettedContainerRO<Holder<Biome>> biomes){super(solid?STONE:AIR,biomes);}
  private BlockState original(){return super.getBlockState(0,0,0);}
  private LevelChunkSection own(){
   var s=detached;
   if(s!=null)return s;
   synchronized(this){
    if(detached==null)detached=new LevelChunkSection(template(super.getBlockState(0,0,0)),super.getBiomes());
    return detached;
   }
  }
  @Override public PalettedContainer<BlockState> getStates(){return own().getStates();}
  @Override public BlockState getBlockState(int x,int y,int z){
   var s=detached;return s==null?super.getBlockState(x,y,z):s.getBlockState(x,y,z);
  }
  @Override public net.minecraft.world.level.material.FluidState getFluidState(int x,int y,int z){
   var s=detached;return s==null?super.getFluidState(x,y,z):s.getFluidState(x,y,z);
  }
  @Override public BlockState setBlockState(int x,int y,int z,BlockState b){return setBlockState(x,y,z,b,true);}
  @Override public BlockState setBlockState(int x,int y,int z,BlockState b,boolean lock){
   if(detached==null&&super.getBlockState(x,y,z)==b)return b;
   return own().setBlockState(x,y,z,b,lock);
  }
  @Override public void acquire(){own().acquire();}
  @Override public void release(){own().release();}
  @Override public void recalcBlockCounts(){
   var s=detached;if(s==null)super.recalcBlockCounts();else s.recalcBlockCounts();
  }
  @Override public boolean maybeHas(java.util.function.Predicate<BlockState> f){
   var s=detached;return s==null?super.maybeHas(f):s.maybeHas(f);
  }
  @Override public void write(net.minecraft.network.FriendlyByteBuf b){
   var s=detached;
   if(s!=null){s.write(b);return;}
   var palette=super.getStates();
   if(super.getBiomes() instanceof Shared band && band.ready && !band.active
      && b.getClass()==net.minecraft.network.FriendlyByteBuf.class){
    boolean stone=palette==STONE;
    var extra=band.extra;
    var bytes=stone?band.stoneBytes:palette==AIR?band.airBytes:
      extra!=null&&extra.state()==original()?extra.data():null;
    if(bytes!=null){b.writeBytes(bytes);return;}
    int start=b.writerIndex();
    synchronized(palette){super.write(b);}
    int size=b.writerIndex()-start;
    if(size>0&&size<=1024){
     bytes=new byte[size];
     b.getBytes(start,bytes);
     if(stone)band.stoneBytes=bytes;
     else if(palette==AIR)band.airBytes=bytes;
     else if(extra==null)band.extra=new Shared.Extra(original(),bytes);
    }
    return;
   }
   synchronized(palette){super.write(b);}
  }
  @Override public void read(net.minecraft.network.FriendlyByteBuf b){own().read(b);}
  // A biome delta replaces the biome field, never the block palette.
  @Override public synchronized void readBiomes(net.minecraft.network.FriendlyByteBuf b){
   if(detached==null)super.readBiomes(b);else detached.readBiomes(b);
  }
  @Override public void fillBiomesFromNoise(BiomeResolver r,Climate.Sampler s,int x,int y,int z){
   if(detached==null&&super.getBiomes() instanceof Shared band&&band.active){band.fill(r,s,x,y,z);return;}
   own().fillBiomesFromNoise(r,s,x,y,z);
  }
  @Override public Holder<Biome> getNoiseBiome(int x,int y,int z){
   var s=detached;return s==null?super.getNoiseBiome(x,y,z):s.getNoiseBiome(x,y,z);
  }
  @Override public boolean hasOnlyAir(){var s=detached;return s==null?super.hasOnlyAir():s.hasOnlyAir();}
  @Override public boolean isRandomlyTicking(){var s=detached;return s==null?super.isRandomlyTicking():s.isRandomlyTicking();}
  @Override public boolean isRandomlyTickingBlocks(){var s=detached;return s==null?super.isRandomlyTickingBlocks():s.isRandomlyTickingBlocks();}
  @Override public boolean isRandomlyTickingFluids(){var s=detached;return s==null?super.isRandomlyTickingFluids():s.isRandomlyTickingFluids();}
  @Override public int getSerializedSize(){var s=detached;return s==null?super.getSerializedSize():s.getSerializedSize();}
  @Override public PalettedContainerRO<Holder<Biome>> getBiomes(){var s=detached;return s==null?super.getBiomes():s.getBiomes();}
 }
 // The lower band is still untouched during surface rules. Keep Y=-97 readable
 // for vanilla's downward stone-depth lookahead. Restore scope on nested calls.
 private static final ThreadLocal<ChunkAccess> surfaceChunk=new ThreadLocal<>();
 public static int surfaceFloor(int original,ChunkAccess chunk){
  return original==-1024 && surfaceChunk.get()==chunk ? -96 : original;
 }
 private boolean canTrim(ChunkAccess c){
  if(!SHARE||!tall||c.getClass()!=ProtoChunk.class||c.getMinBuildHeight()!=-1024
      ||c.getMaxBuildHeight()!=1024||getMinY()!=-96||c.getBelowZeroRetrogen()!=null)return false;
  var a=c.getSections();
  for(int i=0;i<c.getSectionIndex(-96);i++){
   var s=a[i];
   if(pristine(s)==Blocks.AIR.defaultBlockState())continue;
   if(!s.hasOnlyAir()||s.maybeHas(b->b!=Blocks.AIR.defaultBlockState()))return false;
  }
  return true;
 }
 final void surface(ChunkAccess chunk,Runnable action){
  if(!tall){action.run();return;}
  boolean trim=canTrim(chunk);
  if(chunk.getMinBuildHeight()!=-1024||chunk.getMaxBuildHeight()!=1024||getMinY()!=-96)throw new IllegalStateException("height");
  foundation(chunk);
  if(trim){
   var previous=surfaceChunk.get();
   surfaceChunk.set(chunk);
   try {action.run();}
   finally {if(previous==null)surfaceChunk.remove();else surfaceChunk.set(previous);}
  }else action.run();
  var pos=new net.minecraft.core.BlockPos.MutableBlockPos();
  for(int y=-96;y<-90;y++)for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   pos.set(chunk.getPos().getMinBlockX()+x,y,chunk.getPos().getMinBlockZ()+z);
   if(chunk.getBlockState(pos).is(Blocks.BEDROCK))chunk.setBlockState(pos,Blocks.DEEPSLATE.defaultBlockState(),false);
  }
  var sections=chunk.getSections();
  if(SHARE)for(int i=chunk.getSectionIndex(336);i<sections.length;i++){
   var top=sections[i];
   if(top.getClass()==LevelChunkSection.class&&top.hasOnlyAir()&&!top.maybeHas(b->b!=Blocks.AIR.defaultBlockState()))
    sections[i]=new Uniform(false,top.getBiomes());
  }
 }
 private void foundation(ChunkAccess chunk){
  var sections=chunk.getSections();
  for(int i=0;i<chunk.getSectionIndex(-96);i++){
   var old=sections[i];
   if(pristine(old)!=Blocks.AIR.defaultBlockState()&&
        (!old.hasOnlyAir()||old.maybeHas(v->v!=Blocks.AIR.defaultBlockState()))){
    // Preserve existing solids without dropping an entire 4096-block foundation.
    for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=0;y<16;y++){
     if(i==0&&y==0)old.setBlockState(x,y,z,Blocks.BEDROCK.defaultBlockState());
     else if(old.getBlockState(x,y,z).isAir())old.setBlockState(x,y,z,Blocks.DEEPSLATE.defaultBlockState());
    }
    continue;
   }
   if(SHARE&&i>0){sections[i]=new Uniform(true,old.getBiomes());continue;}
   var blocks=new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,Blocks.DEEPSLATE.defaultBlockState(),PalettedContainer.Strategy.SECTION_STATES);
   if(i==0)for(int x=0;x<16;x++)for(int z=0;z<16;z++)blocks.set(x,0,z,Blocks.BEDROCK.defaultBlockState());
   sections[i]=new LevelChunkSection(blocks,old.getBiomes());
  }
 }
 // Rebuild only at a full load boundary, before handing a new chunk to the caller.
 // Never assume matching biome palettes on the basis of height or biome at one point.
 private static boolean same(PalettedContainerRO<Holder<Biome>> a,PalettedContainerRO<Holder<Biome>> b){
  if(a==b)return true;
  for(int y=0;y<4;y++)for(int z=0;z<4;z++)for(int x=0;x<4;x++)
   if(a.get(x,y,z)!=b.get(x,y,z))return false;
  return true;
 }
 private static final java.util.Set<Block> ROCKS=java.util.Set.of(Blocks.STONE,Blocks.GRANITE,Blocks.DIORITE,
  Blocks.ANDESITE,Blocks.TUFF,Blocks.CALCITE,Blocks.BASALT,Blocks.BLACKSTONE,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,
  Blocks.NETHERRACK,Blocks.SMOOTH_BASALT,Blocks.DEEPSLATE);
 private static final java.util.concurrent.ConcurrentMap<BlockState,PalettedContainer<BlockState>> OTHERS=new java.util.concurrent.ConcurrentHashMap<>();
 private static PalettedContainer<BlockState> palette(BlockState b){
  if(b==Blocks.AIR.defaultBlockState())return Uniform.AIR;
  if(b==Blocks.DEEPSLATE.defaultBlockState())return Uniform.STONE;
  if(!eligible(b))throw new IllegalArgumentException();
  return OTHERS.computeIfAbsent(b,Uniform::template);
 }
 public static boolean eligible(BlockState s){
  return s==Blocks.AIR.defaultBlockState()||ROCKS.contains(s.getBlock()) && s==s.getBlock().defaultBlockState();
 }
 public static boolean band(int i){return i>0 && i<58 || i>=85 && i<128;}
 public static boolean target(net.minecraft.world.level.Level w){
  return SHARE&&w.getMinBuildHeight()==-1024&&w.getMaxBuildHeight()==1024&&w.dimensionTypeRegistration().is(net.minecraft.resources.ResourceLocation.parse("strata:tall"));
 }
 public static final class Decode {
  public Shared shared;
  public boolean client;
  public int pos,index,len;
  public LevelChunkSection previous;

  public static final boolean PACKET=!Boolean.getBoolean("strata.height.noPacketReuse");
  public boolean allowed;
 }
 public static LevelChunkSection receive(LevelChunkSection raw,Decode d){
  if(raw.getClass()!=LevelChunkSection.class&&!(raw instanceof Uniform))return raw;
  var state=raw.getBlockState(0,0,0);
  if(!eligible(state)||raw.isRandomlyTicking()||raw.hasOnlyAir()!=state.isAir()||raw.maybeHas(v->v!=state))return raw;
  var b=raw.getBiomes();
  // Sodium clones a native palette through its PalettedContainer extension.
  // Only the server may expose the Shared wrapper.
  if(d.client)return b instanceof PalettedContainer<?> ? new Uniform(state,b) : raw;
  if(d.shared==null||!same(d.shared,b)){d.shared=new Shared(b);d.shared.ready=true;}
  return new Uniform(state,d.shared);
 }
 public static LevelChunkSection duplicate(LevelChunkSection src){
  var b=src.getBiomes();
  if(b instanceof PalettedContainer<?>){
   @SuppressWarnings("unchecked") var nativePalette=(PalettedContainer<Holder<Biome>>)b;
   b=nativePalette.copy();
  }
  return new Uniform(src.getBlockState(0,0,0),b);
 }
 public static boolean canRepeat(LevelChunkSection s){return s instanceof Uniform u&&u.detached==null;}
 public static void compact(LevelChunk c){
  if(!target(c.getLevel()))return;
  var a=c.getSections();var d=new Decode();
  for(int i=1;i<a.length;i++)if(band(i)&&!canRepeat(a[i]))a[i]=receive(a[i],d);
 }
}
