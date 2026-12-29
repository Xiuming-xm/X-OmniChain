package com.xiuming.xomnichain.forge;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.event.XocModEvents;
import com.xiuming.xomnichain.item.ChainToolItem;
import com.xiuming.xomnichain.net.XocNet;
import com.xiuming.xomnichain.platform.XocPlatform;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(XOmniChain.MOD_ID)
public final class XOmniChainForge
{
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, XOmniChain.MOD_ID);

    public static final RegistryObject<ChainToolItem> CHAIN_TOOL =
            ITEMS.register("chain_tool", () -> new ChainToolItem(new Item.Properties()));

    public XOmniChainForge()
    {
        XocPlatform.install(new ForgePlatform());
        XocNet.init();
        ForgeNetwork.register();

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        modBus.addListener(XOmniChainForge::commonSetup);
        modBus.addListener(XOmniChainForge::buildTabs);

        if (isClient())
        {
            ForgeClientInit.register(modBus);
        }

        ForgeEvents.register();
    }

    private static void commonSetup(FMLCommonSetupEvent event)
    {
        event.enqueueWork(() ->
        {
            XOmniChain.CHAIN_TOOL = CHAIN_TOOL.get();
            XocModEvents.commonSetup();
        });
    }

    private static void buildTabs(BuildCreativeModeTabContentsEvent event)
    {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
        {
            event.accept(new ItemStack(CHAIN_TOOL.get()));
        }
    }

    private static boolean isClient()
    {
        try
        {
            return "CLIENT".equals(String.valueOf(FMLEnvironment.class.getField("dist").get(null)));
        }
        catch (ReflectiveOperationException absent)
        {
            return false;
        }
    }
}
