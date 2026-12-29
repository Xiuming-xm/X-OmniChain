package com.xiuming.xomnichain.fabric;

import com.xiuming.xcore.fabric.XCoreConfigScreen;
import com.xiuming.xomnichain.client.config.XocConfigManager;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.screens.Screen;

public final class XOmniChainModMenu implements ModMenuApi
{
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory()
    {
        return (Screen parent) -> new XCoreConfigScreen(XocConfigManager.store(), parent, "xomnichain.gui.title");
    }
}
