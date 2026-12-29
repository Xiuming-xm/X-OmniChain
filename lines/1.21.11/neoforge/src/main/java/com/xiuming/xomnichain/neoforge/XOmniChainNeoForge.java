package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
            ITEMS.register("chain_tool", () -> new ChainToolItem(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM,
                            Identifier.fromNamespaceAndPath(XOmniChain.MOD_ID, "chain_tool")))));

    public XOmniChainNeoForge(IEventBus modBus, ModContainer container)
    {
        XocPlatform.install(new NeoForgePlatform());
        XocNet.init();
        XOmniChainNeoForgeCompat.install();
        ITEMS.register(modBus);

        NeoForgeModEvents.register(modBus);
        NeoForgeEvents.register();

        if (isClientDist())
        {
            NeoForgeClientModEvents.register(modBus);
            NeoForgeClientEvents.register();
        }

        XOmniChain.LOGGER.info("[chain] X-OmniChain {} loaded (build {}, neoforge)",
                container.getModInfo().getVersion(), XOmniChain.BUILD);
    }

    private static boolean isClientDist()
    {
        try
        {
            Class<?> env = Class.forName("net.neoforged.fml.loading.FMLEnvironment");
            try
            {
                return "CLIENT".equals(String.valueOf(env.getMethod("getDist").invoke(null)));
            }
            catch (NoSuchMethodException older)
            {
                return "CLIENT".equals(String.valueOf(env.getField("dist").get(null)));
            }
        }
        catch (ReflectiveOperationException absent)
        {
            return false;
        }
    }
}
