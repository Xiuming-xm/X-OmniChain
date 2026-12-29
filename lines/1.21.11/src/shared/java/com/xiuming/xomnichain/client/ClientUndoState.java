package com.xiuming.xomnichain.client;

public final class ClientUndoState
{

    private static boolean available;

    private static int ticksLeft;

    private ClientUndoState()
    {
    }

    public static void update(boolean available, int seconds)
    {
        ticksLeft = available ? Math.max(0, seconds) * 20 : 0;
        ClientUndoState.available = available && ticksLeft > 0;
    }

    public static void tick()
    {
        if (available && ticksLeft > 0)
        {
            ticksLeft--;

            if (ticksLeft <= 0)
            {
                available = false;
            }
        }
    }

    public static void clear()
    {
        available = false;
        ticksLeft = 0;
    }

    public static boolean available()
    {
        return available && ticksLeft > 0;
    }

    public static int secondsLeft()
    {
        return available() ? (ticksLeft + 19) / 20 : 0;
    }
}
