package com.xiuming.xomnichain.fabric;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.core.Registry;

final class RegistryHolder
{
    private RegistryHolder()
    {
    }

    static Item register(Item item)
    {
        return Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath(XOmniChain.MOD_ID, "chain_tool"), item);
    }
}
