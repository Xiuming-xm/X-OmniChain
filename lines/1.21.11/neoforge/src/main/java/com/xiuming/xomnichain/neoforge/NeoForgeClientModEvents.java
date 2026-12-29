package com.xiuming.xomnichain.neoforge;

import com.xiuming.xcore.neoforge.XCoreConfigScreen;
import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.xiuming.xomnichain.client.config.XocUiSelfCheck;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

final class NeoForgeClientModEvents
{
    private NeoForgeClientModEvents()
    {
    }

    static void register(IEventBus modBus)
    {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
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
        }));
    }
}
