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
public final class FieldRenderer extends MobRenderer<FieldAnimal,FieldRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        for(var k:FieldAnimal.Species.values()) event.registerEntityRenderer(k.type.get(),ctx->new FieldRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private FieldRenderer(EntityRendererProvider.Context ctx,FieldAnimal.Species k) {
        super(ctx,new Body(k),k.width*.36f);
        texture=ResourceLocation.parse("strata:textures/entity/"+k.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(FieldAnimal animal) { return texture; }

    // Recess the attending bird into the hollow, leaving its head at the opening.
    @Override protected void scale(FieldAnimal bird,PoseStack pose,float partial) {
        if(bird.kind.habitat!=FieldAnimal.Habitat.WOODS || bird.flying()) return;
        var state=bird.level().getBlockState(bird.blockPosition());
        if(!state.is(Strata.HOLLOW.get()) || Hollow.resident(state.getValue(Hollow.BROOD))!=bird.kind) return;
        float peek=.5f+.5f*Mth.sin((bird.tickCount+partial)*.055f);
        pose.translate(0,0,.27f-.15f*peek);
        pose.scale(.83f,.68f+.16f*peek,.72f);
    }

    static final class Body extends EntityModel<FieldAnimal> {
        private final ModelPart root;
        private final MeshDefinition mesh=new MeshDefinition();
        private final java.util.Map<String,float[]> sizes=new java.util.HashMap<>();
        private final FieldAnimal.Species kind;
        private boolean lit;

        private void cube(String id,int c,float x,float y,float z,float w,float h,float d) {
            float left=id.startsWith("wing")?(x<0?-1:0):-.5f;
            mesh.getRoot().addOrReplaceChild(id,CubeListBuilder.create().texOffs((c%4)*4,(c/4)*2)
                    .addBox(left,-.5f,-.5f,1,1,1),PartPose.offset(x,24-y,z));
            sizes.put(id,new float[]{w,h,d});
        }
        Body(FieldAnimal.Species k) {
            kind=k;
            if(k.bank()) BankModel.build(k,this::cube);
            else if(k.insect()) {
                boolean small=k==FieldAnimal.Species.FIREFLY;
                cube("body",0,0,1,0,.9f,.8f,small?1.6f:4);
                cube("head",2,0,1,small?-1:-2,1.2f,1,1);
                cube("tip",7,0,1,small?1:3,.8f,.75f,small?1:2);
                for(int s:new int[]{-1,1}) {
                    cube("wing"+s,3,s*.35f,1.4f,-.5f,small?1.3f:3,.16f,1);
                    if(!small) cube("wingBack"+s,6,s*.35f,1.3f,.7f,2.6f,.14f,.8f);
                }
            } else if(!k.flies()) {
                cube("body",0,0,3.6f,0,6,5,10);
                cube("belly",1,0,2,-1,5,2,8);
                cube("head",2,0,5,-6,5,4.8f,5);
                cube("chin",6,0,4,-8.5f,4,2,2);
                cube("nose",5,0,4.8f,-9.6f,1.5f,1,.8f);
                cube("tail",3,0,3,7,2.6f,2,6);
                for(int s:new int[]{-1,1}) {
                    cube("eye"+s,4,s*1.6f,5.7f,-8.5f,.7f,.7f,.3f);
                    cube("ear"+s,0,s*2.1f,7,-5,1,1.6f,1);
                    for(int end:new int[]{-1,1}) cube("leg"+s+end,7,s*2,1,end*3,1.7f,2,2.6f);
                }
            } else bird(k);
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            sizes.forEach((id,size)->{
                var p=root.getChild(id);
                p.xScale=size[0];p.yScale=size[1];p.zScale=size[2];
            });
            sizes.clear();
        }
        private void bird(FieldAnimal.Species k) {
            boolean crane=k==FieldAnimal.Species.RED_CROWNED_CRANE,duck=k==FieldAnimal.Species.MALLARD;
            boolean owl=k==FieldAnimal.Species.URAL_OWL,heron=k==FieldAnimal.Species.GREY_HERON;
            boolean fisher=k==FieldAnimal.Species.COMMON_KINGFISHER,pecker=k==FieldAnimal.Species.GREAT_SPOTTED_WOODPECKER;
            float scale=crane?1.8f:duck?1.26f:k==FieldAnimal.Species.BLACK_TAILED_GULL?1.36f:heron?1.6f:owl?1.55f:k==FieldAnimal.Species.JAPANESE_TIT?.78f:1;
            float y=crane?12:duck?3.8f:heron?10:scale*4,hy=crane?21:heron?18:y+scale*2.6f,hz=owl?-1.1f:-2.2f*scale;
            float head=owl?6:3.6f*scale, beak=crane?5:duck?2.6f:k==FieldAnimal.Species.BLACK_TAILED_GULL?2.8f:heron?7:fisher?3.4f:pecker?2.3f:1.2f;
            cube("body",0,0,y,0,4*scale,4*scale,5*scale);
            cube("belly",1,0,y-.45f*scale,-1.6f*scale,3.5f*scale,3.4f*scale,2.3f*scale);
            cube("head",2,0,hy,hz,head,head,head);
            cube("bill",5,0,hy-.5f,hz-(head+beak)*.5f,duck?2.3f:scale,duck?.65f:.8f*scale,beak);
            cube("tail",3,0,y,3*scale,2.4f*scale,.8f*scale,(fisher || k==FieldAnimal.Species.BROWN_DIPPER?1.5f:3.5f)*scale);
            if(k==FieldAnimal.Species.BLACK_TAILED_GULL) cube("tailBand",4,0,y+.1f,4.1f*scale,3.4f,1.1f,1.2f);
            if(crane) {
                cube("neck",1,0,16.5f,hz,2.5f,9,2.5f);
                cube("crown",6,0,hy+head*.48f,hz,4,.8f,3.6f);
            }
            if(duck) cube("collar",6,0,hy-head*.49f,hz,4.8f,.5f,4.8f);
            if(heron) cube("neck",1,0,14,-3,2.6f,8,2.8f);
            if(pecker) cube("cap",3,0,hy+head*.46f,hz+.7f,3,.65f,2);
            for(int s:new int[]{-1,1}) {
                cube("cheek"+s,crane?2:6,s*head*.33f,hy-.3f,hz-head*.36f,head*.4f,head*.55f,head*.34f);
                cube("eye"+s,4,s*head*.30f,hy+.3f,hz-head*.54f,owl?1.3f:.7f,owl?1.3f:.7f,.4f);
                cube("wing"+s,3,s*1.8f*scale,y+scale,.4f,6*scale,.7f*scale,4.5f*scale);
                float leg=y-1.65f*scale;
                cube("foot"+s,7,s*scale,leg/2,0,.5f*scale,leg,.6f*scale);
            }
        }
        private static final String[] CAP_HEAD={"head","jaw","muzzle","nose","ear1","ear-1","eye1","eye-1"};
        private static final String[] FACE={"head","eye1","eye-1","bill","tip"};
        @Override public void setupAnim(FieldAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            if(!kind.flies()) {
                if(kind==FieldAnimal.Species.EURASIAN_BEAVER) root.getChild("branch").visible=animal.feeding();
                if(kind==FieldAnimal.Species.CAPYBARA) {
                    float dip=animal.feeding()?1.6f+.35f*Mth.sin(age*.3f):0;
                    for(var id:CAP_HEAD) {
                        var part=root.getChild(id);
                        part.y=part.getInitialPose().y+dip;
                    }
                } else if(kind==FieldAnimal.Species.SALTWATER_CROCODILE) {
                    float swing=Mth.sin(age*.18f)*Math.min(1,speed*3);
                    root.getChild("tailEnd").x=swing;
                    root.getChild("tailTip").x=swing*2;
                    root.getChild("jaw").xRot=animal.isInWater()?0:.11f+.09f*Mth.sin(age*.05f);
                } else root.getChild("tail").yRot=.25f*Mth.sin(age*.28f);
                for(int i=-1;i<=1;i+=2) for(int j=-1;j<=1;j+=2)
                    root.getChild("leg"+i+j).xRot=i*j*speed*Mth.sin(walk*.8f);
                return;
            }
            boolean fly=animal.flying() || (!animal.onGround() && !(kind==FieldAnimal.Species.MALLARD && animal.isInWater()));
            if(kind==FieldAnimal.Species.GREATER_FLAMINGO) {
                if(animal.isInWater()) fly=animal.flying();
                float a=animal.feeding() && !fly?2.36f+.07f*Mth.sin(age*.26f):0;
                float dy=5.5f*(1-Mth.cos(a)),dz=-5.5f*Mth.sin(a);
                var neck=root.getChild("neck");
                neck.xRot=a;
                neck.y=neck.getInitialPose().y+dy;
                neck.z=neck.getInitialPose().z+dz;
                for(var id:FACE) {
                    var part=root.getChild(id);
                    part.y=part.getInitialPose().y+2*dy;
                    part.z=part.getInitialPose().z+2*dz;
                }
            }
            if(kind==FieldAnimal.Species.BROWN_DIPPER)
                root.getChild("tail").xRot=fly?0:.38f+.16f*Mth.sin(age*.33f);
            lit=kind==FieldAnimal.Species.FIREFLY && kind.active(animal.level().getDayTime(),animal.level().isRainingAt(animal.blockPosition()))
                    && Mth.sin(age*.13f+animal.getId())>.1f;
            for(int s=-1;s<=1;s+=2) {
                var wing=root.getChild("wing"+s);
                wing.zRot=s*(fly?.66f*Mth.sin(age*(kind.insect()?2.7f:.78f)):kind.insect()?.16f:1.48f);
                wing.xScale=fly?sizesForWing():kind.insect()?1.2f:wing.zScale*.67f;
                if(kind==FieldAnimal.Species.DRAGONFLY) root.getChild("wingBack"+s).zRot=-wing.zRot;
                if(!kind.insect()) root.getChild("foot"+s).xRot=fly?1.18f:(kind==FieldAnimal.Species.RED_CROWNED_CRANE || kind==FieldAnimal.Species.GREATER_FLAMINGO)?s*.36f*speed*Mth.sin(walk):0;
            }
        }
        private float sizesForWing() {
            return kind.insect()?(kind==FieldAnimal.Species.FIREFLY?1.3f:3):root.getChild("wing1").zScale*4/3;
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            if(lit) root.getChild("tip").visible=false;
            root.render(pose,consumer,light,overlay,color);
            if(lit) {
                var tip=root.getChild("tip");
                tip.visible=true;
                tip.render(pose,consumer,0xf000f0,overlay,color);
            }
        }
    }
}
