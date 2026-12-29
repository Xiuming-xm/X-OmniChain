package com.xiuming.xomnichain.neoforge;

import com.xiuming.xomnichain.compat.ae2.Ae2Bridge;
import com.xiuming.xomnichain.compat.ae2.NeoForgeAe2Ops;
import com.xiuming.xomnichain.compat.backpack.BackpackBridge;
import com.xiuming.xomnichain.compat.backpack.NeoForgeBackpackOps;
import com.xiuming.xomnichain.compat.curios.CuriosBridge;
import com.xiuming.xomnichain.compat.curios.NeoForgeCuriosOps;

public final class XOmniChainNeoForgeCompat
{
    private XOmniChainNeoForgeCompat()
    {
    }

    public static void install()
    {
        Ae2Bridge.install(new NeoForgeAe2Ops());
        BackpackBridge.install(new NeoForgeBackpackOps());
        CuriosBridge.install(new NeoForgeCuriosOps());
    }
}
