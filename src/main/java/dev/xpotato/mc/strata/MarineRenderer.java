package dev.xpotato.mc.strata;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="strata",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class MarineRenderer extends MobRenderer<MarineAnimal,MarineRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:MarineLife.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new MarineRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private MarineRenderer(EntityRendererProvider.Context context,MarineLife.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(MarineAnimal animal) { return texture; }

    static final class Body extends EntityModel<MarineAnimal> {
        private final ModelPart root;
        private final MeshDefinition mesh=new MeshDefinition();
        private final java.util.List<float[]> scales=new java.util.ArrayList<>();
        private final ModelPart[] moving=new ModelPart[12];
        private int count;
        private int glowStart=-1,glowEnd;
        private ModelPart[] glow;
        // One palette cell per cuboid. Model space uses 16 units per block.
        private void box(int c,float x,float y,float z,float w,float h,float d) {
            mesh.getRoot().addOrReplaceChild("p"+scales.size(),CubeListBuilder.create()
                    .texOffs((c%4)*4,(c/4)*2).addBox(-.5f,-.5f,-.5f,1,1,1),PartPose.offset(x,24-y,z));
            scales.add(new float[]{w,h,d});
        }
        Body(MarineLife.Species k) {
            switch(k) {
                case CLOWNFISH, BLUE_TANG -> {
                    boolean blue=k==MarineLife.Species.BLUE_TANG;
                    float h=blue?6:4;
                    box(0,0,4,0,3,h,7);
                    box(1,0,4+h/2,0,1.3f,1,5);
                    box(2,0,4,-2,3.1f,h+.1f,1);
                    box(2,0,4,1,3.1f,h+.1f,1);
                    if(blue) box(1,0,5,1,3.2f,1,5);
                    for(int s:new int[]{-1,1}) box(3,s*1.52f,4.6f,-2.7f,.35f,1,1);
                    box(4,0,4,4.7f,.85f,h*.85f,2.6f);
                    for(int s:new int[]{-1,1}) box(4,s*1.9f,3,0,1.1f,1.6f,2);
                    count=3;
                }
                case BIGFIN_REEF_SQUID, COMMON_OCTOPUS -> {
                    boolean squid=k==MarineLife.Species.BIGFIN_REEF_SQUID;
                    box(0,0,6,1,6,squid?6:7,squid?10:6);
                    box(1,0,4,-2,5,4,4);
                    for(int s:new int[]{-1,1}) {
                        if(squid) box(2,s*3.6f,6,1,1.5f,1,9);
                        box(2,s*2.6f,5,-3,1.5f,2,2);
                        box(3,s*3.3f,5,-3,.5f,1,1.5f);
                    }
                    count=squid?10:8;
                    for(int i=0;i<count;i++) {
                        float t=i*6.283185f/count;
                        if(squid) box(i%2,(i%5-2)*1.1f,2+i/5,-5,.84f,.9f,i%5==2?8:5);
                        else box(i%2,Mth.sin(t)*3.4f,1.6f,Mth.cos(t)*3.4f,1.35f,2.5f,5.8f);
                    }
                }
                case SHORE_CRAB, STREAM_CRAB -> {
                    box(0,0,2.4f,0,6,3,4);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.7f,4,-1.6f,1,1,1);
                        box(1,s*3.5f,2,-3,2.3f,2,2);
                        box(2,s*3.7f,2.6f,-4.4f,1.4f,.8f,1.3f);
                    }
                    for(int s:new int[]{-1,1}) for(int i=0;i<4;i++)
                        box(1,s*3.6f,1,i*1.2f-1.5f,2.8f,1.3f,.7f);
                    count=8;
                }
                case BLUE_DORIS -> {
                    box(0,0,1,0,3,1.6f,6);
                    box(1,0,1.6f,0,3.5f,.6f,6.4f);
                    box(0,0,2,0,2.7f,.5f,5.6f);
                    for(int i=0;i<3;i++) box(3,i%2-.5f,2.3f,i-1,.55f,.2f,.5f);
                    box(2,0,2.8f,1.9f,1.2f,1.2f,1.2f);
                    for(int s:new int[]{-1,1}) box(2,s*.7f,2.8f,-2,.4f,1.4f,.45f);
                    count=2;
                }
                case BLUE_SHARK -> {
                    box(0,0,4,0,5,4.5f,13);
                    box(2,0,2.2f,-1,4.8f,1.5f,12);
                    box(0,0,3.9f,-7,3.8f,2.6f,3);
                    box(1,0,7,0,.7f,3,3);
                    box(1,0,9,.7f,.6f,1.4f,1.5f);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*2.45f,4.2f,-5.6f,.36f,.72f,.8f);
                        box(4,s*4,3,.6f,4,.55f,2.7f);
                        for(int i=0;i<3;i++) box(1,s*2.5f,4,-3.6f+i*.6f,.12f,1.6f,.2f);
                    }
                    box(0,0,4,7.8f,2.6f,2.7f,4);
                    box(1,0,4.6f,10,1,5,2);
                    box(1,0,7.4f,11,.8f,2.5f,1.6f);
                    count=3;
                }
                case RED_STINGRAY -> {
                    box(0,0,1.6f,0,6,1.8f,8);
                    box(2,0,.7f,0,6,.65f,7);
                    box(1,0,1,8,.48f,.46f,10);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.4f,2.6f,-2.1f,.68f,.62f,.72f);
                        box(4,s*3,1.5f,-1.5f,3,1,6);
                    }
                    for(int s:new int[]{-1,1}) box(0,s*5,1.4f,.2f,5,.65f,5.4f);
                    count=2;
                }
                case MOON_JELLY -> {
                    box(0,0,6.4f,0,7,1.9f,7);
                    box(2,0,7.6f,0,5,1,5);
                    for(int s:new int[]{-1,1}) for(int t:new int[]{-1,1})
                        box(3,s*1.25f,8.16f,t*1.25f,1,.18f,1);
                    for(int i=0;i<8;i++) box(i%2==0?4:1,2.4f*Mth.sin(i*.7854f),3.6f,2.4f*Mth.cos(i*.7854f),.48f,4+i%2,.48f);
                    count=8;
                }
                case HAWKSBILL -> {
                    box(1,0,3,0,8,3,10);
                    box(2,0,1.7f,0,7.6f,1,9.6f);
                    for(int i=-1;i<=1;i++) for(int s:new int[]{-1,1})
                        box(i==0?0:4,s*1.65f,4.7f,i*2.85f,3,1.4f,2.6f);
                    box(4,0,3,-6,3.4f,3.2f,3.6f);
                    box(2,0,2.4f,-8,1.6f,1.3f,1);
                    for(int s:new int[]{-1,1}) box(3,s*1.65f,3.4f,-6.7f,.4f,.65f,.7f);
                    for(int s:new int[]{-1,1}) box(4,s*3.1f,2,5,2.4f,.72f,3);
                    for(int s:new int[]{-1,1}) box(4,s*5,2.5f,-2,5,1,2.6f);
                    count=2;
                }
                case BRACKISH_CLAM -> {
                    box(1,0,.4f,0,3.7f,.8f,3.2f);
                    box(0,0,1,0,3.2f,.65f,2.7f);
                    box(4,0,1.5f,.2f,2,.5f,1.8f);
                    box(3,0,.75f,-1.58f,2.8f,.18f,.18f);
                }
                case BLIND_CAVEFISH -> {
                    box(0,0,2,-.8f,2.5f,3.1f,5.4f);
                    box(2,0,.8f,-.9f,2,.6f,4);
                    box(1,0,3.6f,.3f,.3f,1,2);
                    for(int side:new int[]{-1,1}) box(4,side*1.3f,1.8f,-1,.6f,.3f,1.6f);
                    count=1;
                    box(1,0,2,2.6f,.45f,2.8f,2.5f);
                }
                case OLM -> {
                    box(0,0,1.3f,-5,2.5f,1.5f,3);
                    for(int side:new int[]{-1,1}) {
                        for(int g=0;g<3;g++) box(4,side*(1.2f+g*.18f),1.5f,-4.4f+g*.42f,.35f,1+g*.25f,.35f);
                        for(int z:new int[]{-2,2}) box(1,side*1.35f,.55f,z,1.7f,.65f,.55f);
                    }
                    count=7;
                    for(int i=0;i<count;i++) box(i>4?2:0,0,1.2f,-2.8f+i*1.55f,2-i*.26f,1.6f-i*.1f,2);
                }
                case JAPANESE_EEL -> {
                    box(0,0,1.3f,-5,2.4f,2.2f,3.5f);
                    for(int side:new int[]{-1,1}) box(3,side*1.2f,1.7f,-6,.25f,.5f,.5f);
                    box(2,0,.45f,-5,2.3f,.6f,3.4f);
                    count=7;
                    for(int i=0;i<count;i++)
                        box(i>4?1:0,0,1.25f,-2.8f+i*1.55f,2.2f-i*.25f,2.2f-i*.16f,2);
                }
                case YELLOWFIN_GOBY -> {
                    box(0,0,1.4f,-1.8f,3.2f,2.5f,3.2f);
                    box(1,0,1.25f,1,2,1.8f,3.6f);
                    for(int side:new int[]{-1,1}) {
                        box(3,side,2.7f,-2.6f,.8f,.7f,.8f);
                        box(4,side*1.8f,.7f,-.4f,1.4f,.4f,2);
                    }
                    box(4,0,2.5f,1,.5f,1.4f,1.8f);
                    box(4,0,1.2f,3,.5f,2,1.6f);
                    count=1;
                }
                case AYU, FLATHEAD_MULLET, JAPANESE_SARDINE, WHITE_SPOTTED_CHAR, MASU_SALMON, PACIFIC_HERRING, POND_SMELT -> {
                    boolean smelt=k==MarineLife.Species.POND_SMELT || k==MarineLife.Species.JAPANESE_SARDINE;
                    boolean trout=k==MarineLife.Species.MASU_SALMON || k==MarineLife.Species.WHITE_SPOTTED_CHAR;
                    float length=smelt?6:k==MarineLife.Species.FLATHEAD_MULLET?11:9;
                    float h=smelt?2:3.4f;
                    box(0,0,3,0,2.6f,h,length);
                    box(1,0,3+h/2,0,2.5f,.7f,length-1);
                    box(2,0,3-h/2,0,2.4f,.55f,length-.5f);
                    box(1,0,3.5f+h/2,1,.65f,1.25f,2);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.3f,3.4f,1-length/2,.4f,.9f,.95f);
                        if(k==MarineLife.Species.AYU) box(4,s*1.34f,3,-2,.2f,1.1f,1);
                        if(k==MarineLife.Species.JAPANESE_SARDINE)
                            for(int n=0;n<4;n++) box(3,s*1.33f,3.3f,n-1,.18f,.32f,.35f);
                        if(trout) for(int i=0;i<4;i++)
                            box(2,s*1.32f,3.3f+i%2*.4f,i*1.65f-1.8f,.17f,k==MarineLife.Species.MASU_SALMON?1.6f:.55f,.8f);
                        else box(2,s*1.31f,2.8f,.5f,.15f,.4f,length-2);
                    }
                    box(1,0,3,length/2+.8f,1.2f,1.6f,2);
                    box(1,0,3,length/2+2,.65f,h+.4f,1.6f);
                    for(int s:new int[]{-1,1}) box(4,s*1.45f,2,-.7f,.7f,1,2);
                    count=3;
                }
                case COMMON_CARP, CRUCIAN_CARP -> {
                    boolean carp=k==MarineLife.Species.COMMON_CARP;
                    float l=carp?10:7;
                    box(0,0,4,0,4,5,l);
                    box(1,0,6.6f,0,3.2f,1,l-2);
                    box(1,0,7.5f,1,.7f,1.2f,l-4);
                    box(2,0,1.6f,0,3,.8f,l-1);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*2,4.8f,1-l/2,.4f,1,1);
                        if(carp) box(2,s*1.4f,2.1f,-5,.32f,2,.45f);
                        for(int i=0;i<4;i++) box(2,s*2,4+i%2,.5f+i*1.1f-1.8f,.2f,.6f,.72f);
                    }
                    box(4,0,4,l/2+1,1,4,2.5f);
                    for(int s:new int[]{-1,1}) box(4,s*2.1f,3,-1,1,1.8f,2);
                    count=3;
                }
                case LANTERNFISH, PACIFIC_VIPERFISH, GRENADIER -> {
                    boolean longjaw=k==MarineLife.Species.PACIFIC_VIPERFISH;
                    boolean bottom=k==MarineLife.Species.GRENADIER;
                    float len=bottom?8:longjaw?9:5, h=bottom?4:2.6f;
                    box(0,0,2.8f,0,2.6f,h,len);
                    box(2,0,2.8f-h/2,0,2.3f,.5f,len-.3f);
                    box(1,0,3+h/2,0,.6f,1.2f,len*.36f);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*1.28f,3.3f,1-len/2,.42f,1.35f,1.3f);
                        box(1,side*1.5f,2.2f,0,.65f,.64f,1.6f);
                    }
                    if(bottom) {
                        box(0,0,2.8f,-4,3.5f,3.4f,2.4f);
                        box(2,0,1,-5,.34f,1.6f,.34f);
                    } else {
                        if(longjaw) {
                            box(1,0,1.6f,-5.5f,2,.54f,2.8f);
                            box(1,0,3.5f,-5,2,.54f,1.8f);
                            for(int s:new int[]{-1,1}) box(4,s*.7f,2.45f,-6.3f,.24f,1.8f,.26f);
                        }
                        glowStart=scales.size();
                        for(int s:new int[]{-1,1}) for(int i=0;i<4;i++)
                            box(4,s*1.33f,2,(-.28f+i*.18f)*len,.17f,.27f,.34f);
                        glowEnd=scales.size();
                    }
                    for(int i=0;i<3;i++) box(1,0,2.8f,len/2+i*1.22f+.45f,
                            1.5f-i*.5f,bottom?3-i*1.18f:i==2?2.6f:1.25f,1.62f);
                    count=3;
                }
                case FOOTBALLFISH -> {
                    box(0,0,4,0,6,6,7);
                    box(1,0,3,-3.6f,5,3,.6f);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*2.3f,5.7f,-3.4f,.9f,1,1);
                        box(4,s*1.5f,3.8f,-4,.45f,1.6f,.4f);
                        box(4,s*.7f,2.1f,-4,.36f,1.1f,.4f);
                    }
                    box(1,0,8,-1,.45f,2.4f,.45f);
                    box(1,0,9,-3,.45f,.45f,4.3f);
                    box(2,0,8.3f,-5,1.6f,1.6f,1.6f);
                    box(1,0,4,4.4f,1,3.5f,2);
                    count=1;
                }
                case GIANT_ISOPOD -> {
                    box(0,0,2,-3.3f,4,2.8f,2);
                    for(int i=0;i<7;i++) box(i%2==0?0:4,0,2,i-2,5-Math.abs(i-2)*.35f,3-i*.14f,.98f);
                    box(1,0,1.5f,5,3.4f,1.2f,1.2f);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.9f,2.5f,-3.7f,.55f,.85f,1);
                        box(2,s,1.5f,-5.5f,.28f,.28f,3);
                        for(int i=0;i<7;i++) box(2,s*(2.35f-i*.07f),.8f,i-2.9f,1,1.4f,.45f);
                    }
                    count=0;
                }
                case CLEANER_SHRIMP -> {
                    box(0,0,2,0,1.8f,2,5);
                    box(2,0,3,0,.75f,.5f,5);
                    box(1,0,1.5f,3,2.4f,1,1.5f);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*.85f,2.8f,-2.3f,.75f,.75f,.75f);
                        for(int i=0;i<5;i++) box(1,s,1,i*.85f-1.7f,.4f,1.8f,.35f);
                    }
                    for(int s:new int[]{-1,1}) box(2,s,3,-4.5f,.22f,.22f,5);
                    count=2;
                }
            }
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            for(int i=0;i<scales.size();i++) {
                var part=root.getChild("p"+i);
                float[] size=scales.get(i);
                part.xScale=size[0]; part.yScale=size[1]; part.zScale=size[2];
                int index=i-scales.size()+count;
                if(index>=0) moving[index]=part;
            }
            if(glowStart>=0) {
                glow=new ModelPart[glowEnd-glowStart];
                for(int i=0;i<glow.length;i++) glow[i]=root.getChild("p"+(glowStart+i));
            }
            scales.clear();
        }
        @Override public void setupAnim(MarineAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            for(int i=0;i<count;i++) {
                var part=moving[i];
                float wave=Mth.sin(age*.3f+i*1.4f);
                if(animal.kind==MarineLife.Species.RED_STINGRAY || animal.kind==MarineLife.Species.HAWKSBILL) {
                    float sign=i==0?-1:1;
                    float angle=Mth.sin(age*.16f)*(animal.kind==MarineLife.Species.RED_STINGRAY?.18f:.55f);
                    part.zRot=sign*angle;
                    part.x=sign*(2.5f+2.5f*Mth.cos(angle));
                    part.y=24-(animal.kind==MarineLife.Species.RED_STINGRAY?1.4f:2.5f)+2.5f*Mth.sin(angle);
                    continue;
                }
                if(animal.kind==MarineLife.Species.MOON_JELLY) {
                    part.xRot=.22f*Mth.sin(age*.17453f+i*.6f);
                    continue;
                }
                if(animal.kind==MarineLife.Species.BLUE_SHARK) {
                    part.x=(i==0?.4f:1.35f)*Mth.sin(age*.21f);
                    continue;
                }
                if(animal.kind==MarineLife.Species.JAPANESE_EEL || animal.kind==MarineLife.Species.OLM) {
                    float phase=age*.23f-i*.62f;
                    part.x=(i+1)*.19f*Mth.sin(phase);
                    part.yRot=.12f*Mth.sin(phase)-.075f*(i+1)*Mth.cos(phase);
                    continue;
                }
                part.yRot=switch(animal.kind) {
                    case COMMON_OCTOPUS -> i*.7853982f+wave*.16f;
                    case CLEANER_SHRIMP -> (i==0?-.28f:.28f)+wave*.13f;
                    case SHORE_CRAB, STREAM_CRAB -> (i%4-1.5f)*.30f+wave*.12f;
                    case BLUE_DORIS -> wave*.08f;
                    default -> wave*.33f;
                };
                part.xRot=animal.kind==MarineLife.Species.BIGFIN_REEF_SQUID?wave*.16f:0;
            }
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            if(glow!=null) for(var part:glow) part.visible=false;
            root.render(pose,consumer,light,overlay,color);
            if(glow==null) return;
            pose.pushPose();
            root.translateAndRotate(pose);
            for(var part:glow) {
                part.visible=true;
                part.render(pose,consumer,0xF000F0,overlay,color);
            }
            pose.popPose();
        }
    }
}
