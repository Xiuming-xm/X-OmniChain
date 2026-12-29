package com.xiuming.xomnichain.client;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import com.xiuming.xomnichain.XOmniChain;

public final class ClientChatLog
{
    private ClientChatLog()
    {
    }

    public static void onChat(Component message)
    {
        if (message == null)
        {
            return;
        }

        String key = translationKey(message);

        if (key == null || !key.startsWith("xomnichain."))
        {
            return;
        }

        XOmniChain.LOGGER.info("[xoc-cli] {} (key={})", message.getString(), key);
    }

    private static String translationKey(Component component)
    {
        if (component.getContents() instanceof TranslatableContents translatable)
        {
            return translatable.getKey();
        }

        for (Component sibling : component.getSiblings())
        {
            String key = translationKey(sibling);

            if (key != null)
            {
                return key;
            }
        }

        return null;
    }
}
