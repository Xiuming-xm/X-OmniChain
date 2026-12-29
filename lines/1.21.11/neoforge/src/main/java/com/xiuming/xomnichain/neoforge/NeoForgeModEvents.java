package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.event.XocModEvents;
import com.xiuming.xomnichain.net.XocNet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class NeoForgeModEvents
{
    private NeoForgeModEvents()
    {
    }

    static void register(IEventBus modBus)
    {
        modBus.addListener((BuildCreativeModeTabContentsEvent event) ->
        {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
            {
                event.accept(XOmniChain.chainTool());
            }
        });
        modBus.addListener((FMLCommonSetupEvent event) ->
                event.enqueueWork(XocModEvents::commonSetup));
        modBus.addListener((RegisterPayloadHandlersEvent event) ->
        {
            PayloadRegistrar registrar = event.registrar("1");

            IPayloadHandler<XocPayload> handler = (payload, context) ->
            {
                boolean clientSide = context.flow() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND;
                ServerPlayer player = context.player() instanceof ServerPlayer serverPlayer ? serverPlayer : null;
                context.enqueueWork(() -> XocNet.dispatch(payload.messageType(), payload.data(), clientSide, player));
            };
            registrar.playBidirectional(XocPayload.ID, XocPayload.CODEC, handler, handler);
        });
    }
}
