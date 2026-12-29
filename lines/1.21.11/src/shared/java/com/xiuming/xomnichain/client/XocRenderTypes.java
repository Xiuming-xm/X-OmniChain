package com.xiuming.xomnichain.client;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

public final class XocRenderTypes
{
    private XocRenderTypes()
    {
    }

    public static RenderType solidLines()
    {
        return RenderTypes.LINES;
    }

    public static RenderType hiddenLines()
    {
        return RenderTypes.LINES_TRANSLUCENT;
    }
}
