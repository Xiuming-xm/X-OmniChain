package com.xiuming.xomnichain.fabric;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.xiuming.xcore.fabric.XCoreConfigScreen;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.ClientChatLog;
import com.xiuming.xomnichain.client.ClientEvents;
import com.xiuming.xomnichain.client.HudRenderer;
import com.xiuming.xomnichain.client.OutlineRenderer;
import com.xiuming.xomnichain.client.XocRenderTypes;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.config.XocUiSelfCheck;
import com.xiuming.xomnichain.net.XocNet;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class XOmniChainFabricClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        XocConfigManager.init(FabricLoader.getInstance().getConfigDir());
        XocConfigManager.installScreenFactory(
                (store, parent, titleKey) -> new XCoreConfigScreen(store, parent, titleKey));

        if (XocConfigManager.isAvailable())
        {
            XocUiSelfCheck.install();
        }

        ClientPlayNetworking.registerGlobalReceiver(FabricXocPayload.ID,
                (client, handler, buf, responseSender) ->
                {
                    String messageType = buf.readUtf(64);
                    byte[] data = buf.readByteArray();
                    client.execute(() -> XocNet.dispatch(messageType, data, true, null));
                });

        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                new ResourceLocation("minecraft", "xoc_lines"),
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                XocRenderTypes::acceptShader));

        ClientTickEvents.END_CLIENT_TICK.register(ClientEvents::onClientTick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientEvents.onLogin());

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> ClientChatLog.onChat(message));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, timestamp) ->
                ClientChatLog.onChat(message));

        HudRenderCallback.EVENT.register((graphics, tickCounter) ->
                HudRenderer.onRenderGui(Minecraft.getInstance(), graphics));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context ->
                OutlineRenderer.onRenderLevel(context.matrixStack(), context.camera().getPosition()));
    }
}
