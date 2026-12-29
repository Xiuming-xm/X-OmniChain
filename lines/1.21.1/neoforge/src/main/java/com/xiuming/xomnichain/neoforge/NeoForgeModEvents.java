package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.event.XocModEvents;
import com.xiuming.xomnichain.net.XocNet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = XOmniChain.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class NeoForgeModEvents
{
    private NeoForgeModEvents()
    {
    }

    @SubscribeEvent
    public static void buildTabs(BuildCreativeModeTabContentsEvent event)
    {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
        {
            event.accept(XOmniChain.chainTool());
        }
    }

    @SubscribeEvent
    public static void commonSetup(FMLCommonSetupEvent event)
    {
        event.enqueueWork(XocModEvents::commonSetup);
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event)
    {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playBidirectional(XocPayload.ID, XocPayload.CODEC, (payload, context) ->
        {
            boolean clientSide = context.flow().isClientbound();
            ServerPlayer player = context.player() instanceof ServerPlayer serverPlayer ? serverPlayer : null;
            context.enqueueWork(() -> XocNet.dispatch(payload.messageType(), payload.data(), clientSide, player));
        });
    }
}
