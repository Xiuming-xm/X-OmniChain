package com.xiuming.xomnichain.forge;

import net.minecraft.client.Minecraft;

final class ForgeClientNet
{
    private ForgeClientNet()
    {
    }

    static boolean canSend()
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            return minecraft.getConnection() != null
                    && ForgeNetwork.CHANNEL.isRemotePresent(minecraft.getConnection().getConnection());
        }
        catch (Throwable error)
        {
            return false;
        }
    }
}
