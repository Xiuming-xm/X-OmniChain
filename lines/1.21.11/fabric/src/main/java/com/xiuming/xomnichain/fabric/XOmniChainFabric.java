package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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

        Identifier toolId = Identifier.fromNamespaceAndPath(XOmniChain.MOD_ID, "chain_tool");
        chainTool = new ChainToolItem(new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, toolId)));
        RegistryHolder.register(chainTool);

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(new ItemStack(chainTool)));

        PayloadTypeRegistry.playC2S().register(FabricXocPayload.ID, FabricXocPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FabricXocPayload.ID, FabricXocPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(FabricXocPayload.ID, (payload, context) ->
        {
            net.minecraft.server.level.ServerPlayer player = context.player();
            context.server().execute(() -> XocNet.dispatch(payload.messageType(), payload.data(), false, player));
        });

        FabricEvents.register();
        XOmniChain.LOGGER.info("[chain] X-OmniChain {} loaded (build {}, fabric)", XOmniChain.BUILD, "fabric");
    }
}
