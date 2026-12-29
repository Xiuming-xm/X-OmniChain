package com.xiuming.xomnichain.event;

import com.xiuming.xomnichain.XOmniChain;
import com.xiuming.xomnichain.compat.curios.CuriosBridge;

public final class XocModEvents
{
    private XocModEvents()
    {
    }

    public static void commonSetup()
    {
        CuriosBridge.register(XOmniChain.chainTool());
    }
}
