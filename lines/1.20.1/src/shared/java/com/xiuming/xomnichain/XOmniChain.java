package com.xiuming.xomnichain;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.world.item.Item;

public final class XOmniChain
{
    public static final String MOD_ID = "xomnichain";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    public static final String BUILD = "1.9.0";

    public static volatile boolean TRACE = Boolean.getBoolean("xomnichain.trace");

    public static Item CHAIN_TOOL;

    private XOmniChain()
    {
    }

    public static Item chainTool()
    {
        if (CHAIN_TOOL == null)
        {
            throw new IllegalStateException("xomnichain: chain tool is not registered yet");
        }

        return CHAIN_TOOL;
    }
}
