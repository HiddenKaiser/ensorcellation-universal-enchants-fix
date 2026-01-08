package com.jack.uepatch;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("ue_priority_patch")
public class UEPriorityPatch {

    public UEPriorityPatch() {
        FMLJavaModLoadingContext.get().getModEventBus().register(this);
    }

    @SubscribeEvent
    public void onCommonSetup(FMLCommonSetupEvent event) {
        // Load UE json rules once during common setup (runs on server and client).
        event.enqueueWork(UEJsonRules::init);
    }
}
