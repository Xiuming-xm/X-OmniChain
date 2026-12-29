package com.xiuming.xomnichain.neoforge;

import java.io.IOException;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.xiuming.xcore.neoforge.XCoreConfigScreen;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.XocRenderTypes;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.config.XocUiSelfCheck;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(modid = XOmniChain.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoForgeClientModEvents
{
    private NeoForgeClientModEvents()
    {
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event)
    {
        try
        {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(XOmniChain.MOD_ID, "xoc_lines"),
                    DefaultVertexFormat.POSITION_COLOR_NORMAL);

            event.registerShader(shader, XocRenderTypes::acceptShader);
        }
        catch (IOException e)
        {
            XOmniChain.LOGGER.error("Failed to load the xoc_lines shader; outlines will be missing", e);
        }
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event)
    {
        event.enqueueWork(() ->
        {
            XocConfigManager.init(FMLPaths.CONFIGDIR.get());
            XocConfigManager.installScreenFactory(
                    (store, parent, titleKey) -> new XCoreConfigScreen(store, parent, titleKey));

            if (!XocConfigManager.isAvailable())
            {
                return;
            }

            XocUiSelfCheck.install();

            ModList.get().getModContainerById(XOmniChain.MOD_ID).ifPresent(container ->
                    container.registerExtensionPoint(IConfigScreenFactory.class,
                            (IConfigScreenFactory) (mod, parent) ->
                                    new XCoreConfigScreen(XocConfigManager.store(), parent,
                                            "xomnichain.gui.title")));
        });
    }
}
