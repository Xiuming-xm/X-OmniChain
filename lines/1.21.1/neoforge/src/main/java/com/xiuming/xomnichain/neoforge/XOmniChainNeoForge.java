package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(XOmniChain.MOD_ID)
public final class XOmniChainNeoForge
{
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(XOmniChain.MOD_ID);

    public static final DeferredItem<ChainToolItem> CHAIN_TOOL =
            ITEMS.registerItem("chain_tool", ChainToolItem::new, new Item.Properties());

    public XOmniChainNeoForge(IEventBus modBus, ModContainer container)
    {
        XocPlatform.install(new NeoForgePlatform());
        XocNet.init();
        XOmniChainNeoForgeCompat.install();
        ITEMS.register(modBus);
        XOmniChain.LOGGER.info("[chain] X-OmniChain {} loaded (build {}, neoforge)",
                container.getModInfo().getVersion(), XOmniChain.BUILD);
    }
}
