package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class XOmniChainFabric implements ModInitializer
{
    public static ChainToolItem chainTool;

    @Override
    public void onInitialize()
    {
        XocPlatform.install(new FabricPlatform());
        XocNet.init();

        chainTool = new ChainToolItem(new Item.Properties());
        RegistryHolder.register(chainTool);

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(new ItemStack(chainTool)));

        ServerPlayNetworking.registerGlobalReceiver(FabricXocPayload.ID,
                (server, player, handler, buf, responseSender) ->
                {
                    String messageType = buf.readUtf(64);
                    byte[] data = buf.readByteArray();
                    server.execute(() -> XocNet.dispatch(messageType, data, false, player));
                });

        FabricEvents.register();
        XOmniChain.LOGGER.info("[chain] X-OmniChain {} loaded (build {}, fabric)", XOmniChain.BUILD, "fabric");
    }
}
