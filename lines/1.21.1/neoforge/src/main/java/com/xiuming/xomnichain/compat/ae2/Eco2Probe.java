package com.xiuming.xomnichain.compat.ae2;

import java.lang.reflect.Method;
import java.util.Collection;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

final class Eco2Probe
{
    private static final String[] CONTROLLER_CLASSES = {
            "cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity",
            "cn.dancingsnow.neoecoprototype.blockentity.storage.SimplifyStorageControllerBlockEntity"
    };

    private Eco2Probe()
    {
    }

    static String describe(Level level, BlockPos pos)
    {
        if (level == null || pos == null || !level.isLoaded(pos))
        {
            return null;
        }

        Object entity = level.getBlockEntity(pos);

        if (entity == null)
        {
            return null;
        }

        String name = entity.getClass().getName();
        boolean known = false;

        for (String candidate : CONTROLLER_CLASSES)
        {
            if (candidate.equals(name))
            {
                known = true;
                break;
            }
        }

        if (!known)
        {
            return null;
        }

        StringBuilder out = new StringBuilder();
        out.append("eco=").append(entity.getClass().getSimpleName());

        String text = call(entity, "storageDiagnosticText");

        if (text != null && !text.isBlank())
        {
            out.append(" text=").append(text.replace('\n', ' '));
        }

        Object faults = callRaw(entity, "storageFailures");

        if (faults instanceof Collection<?> collection && !collection.isEmpty())
        {
            out.append(" faults=").append(collection);
        }

        return out.toString();
    }

    private static String call(Object target, String method)
    {
        Object value = callRaw(target, method);

        return value == null ? null : String.valueOf(value);
    }

    private static Object callRaw(Object target, String method)
    {
        try
        {
            Method m = target.getClass().getMethod(method);

            return m.invoke(target);
        }
        catch (Throwable ignored)
        {

            return null;
        }
    }
}
