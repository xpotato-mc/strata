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
public final class LargeAnimalRenderer extends MobRenderer<LargeAnimal,LargeAnimalRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:LargeAnimal.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new LargeAnimalRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private LargeAnimalRenderer(EntityRendererProvider.Context context,LargeAnimal.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(LargeAnimal animal) { return texture; }

    static final class Body extends EntityModel<LargeAnimal> {
        private final ModelPart root,head;
        private final ModelPart[] legs=new ModelPart[4];
        private final float reach;

        Body(LargeAnimal.Species kind) {
            var geometry=new LargeModel(kind);
            reach=geometry.reach;
            var mesh=new MeshDefinition();
            var neck=mesh.getRoot().addOrReplaceChild("head",CubeListBuilder.create(),
                    PartPose.offset(0,24-geometry.pivotY,geometry.pivotZ));
            add(mesh.getRoot(),"b",geometry.body,0,24,0);
            add(neck,"h",geometry.head,0,geometry.pivotY,geometry.pivotZ);
            add(mesh.getRoot(),"leg",geometry.legs,0,24,0);
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            head=root.getChild("head");
            scale(root,"b",geometry.body);
            scale(head,"h",geometry.head);
            scale(root,"leg",geometry.legs);
            for(int i=0;i<4;i++) legs[i]=root.getChild("leg"+i);
        }
        private static void add(net.minecraft.client.model.geom.builders.PartDefinition parent,String key,
                                java.util.List<LargeModel.Box> boxes,float x,float y,float z) {
            int i=0;
            for(var b:boxes) parent.addOrReplaceChild(key+i++,CubeListBuilder.create()
                    .texOffs((b.color()%4)*4,(b.color()/4)*2).addBox(-.5f,-.5f,-.5f,1,1,1),
                    PartPose.offset(b.x()-x,y-b.y(),b.z()-z));
        }
        private static void scale(ModelPart parent,String key,java.util.List<LargeModel.Box> boxes) {
            int i=0;
            for(var b:boxes) {
                var part=parent.getChild(key+i++);
                part.xScale=b.w(); part.yScale=b.h(); part.zScale=b.d();
            }
        }
        @Override public void setupAnim(LargeAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            float bend=animal.feedingPose();
            head.xRot=(1-Math.abs(bend))*Mth.clamp(pitch*.01745f,-.32f,.32f)+bend*(reach+.035f*Mth.sin(age*.45f));
            if(animal.activity()!=LandAnimal.Activity.FEED) head.xRot+=Math.min(.43f,animal.tilt(age-animal.tickCount))*(1-Math.abs(bend));
            head.yRot=Mth.clamp(yaw*.01745f,-.5f,.5f);
            for(int i=0;i<legs.length;i++) {
                var leg=legs[i];
                leg.xRot=Mth.cos(walk*.68f)*Math.min(speed,1f)*.58f*(i==0 || i==3?1:-1);
                float fold=animal.tuck(age-animal.tickCount);
                leg.xRot=leg.xRot*(1-fold)+(i%2==0?1:-1)*fold*1.03f;
                leg.z=leg.getInitialPose().z+leg.yScale*.5f*Mth.sin(leg.xRot);
                leg.y=leg.getInitialPose().y+leg.yScale*.5f*(Mth.cos(leg.xRot)-1);
            }
            root.y=legs[0].yScale*(1-Mth.cos(animal.tuck(age-animal.tickCount)*1.03f));
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
