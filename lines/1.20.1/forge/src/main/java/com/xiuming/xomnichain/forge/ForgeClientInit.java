package com.xiuming.xomnichain.forge;

import java.io.IOException;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.xiuming.xcore.forge.XCoreConfigScreen;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.XocRenderTypes;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.config.XocUiSelfCheck;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;

final class ForgeClientInit
{
    private ForgeClientInit()
    {
    }

    static void register(IEventBus modBus)
    {
        modBus.addListener(ForgeClientInit::onRegisterShaders);
        modBus.addListener(ForgeClientInit::onClientSetup);
        ForgeClientEvents.register();
    }

    private static void onRegisterShaders(RegisterShadersEvent event)
    {
        try
        {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), "xoc_lines",
                    DefaultVertexFormat.POSITION_COLOR_NORMAL);

            event.registerShader(shader, XocRenderTypes::acceptShader);
        }
        catch (IOException error)
        {
            XOmniChain.LOGGER.error("Failed to load the xoc_lines shader; outlines will fall back to vanilla lines", error);
        }
    }

    private static void onClientSetup(FMLClientSetupEvent event)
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

            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) ->
                            new XCoreConfigScreen(XocConfigManager.store(), parent, "xomnichain.gui.title")));
        });
    }
}
