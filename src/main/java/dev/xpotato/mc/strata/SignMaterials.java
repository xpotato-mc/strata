package dev.xpotato.mc.strata;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.level.block.SignBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="strata",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class SignMaterials {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            // Sheets normally snapshots all wood types after registry events.
            for(var f:Carpentry.families.values()) {
                var wood=SignBlock.getWoodType(f.sign().get());
                if(Sheets.getSignMaterial(wood)==null || Sheets.getHangingSignMaterial(wood)==null)
                    Sheets.addWoodType(wood);
            }
        });
    }
}
