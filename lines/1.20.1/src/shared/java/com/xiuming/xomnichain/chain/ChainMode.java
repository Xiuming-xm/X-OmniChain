package com.xiuming.xomnichain.chain;

public enum ChainMode
{
    NORMAL("normal"),
    SHAPE("shape"),
    BLAST("blast"),
    BIND("bind");

    private final String id;

    ChainMode(String id)
    {
        this.id = id;
    }

    public String id()
    {
        return this.id;
    }

    public ChainMode next(boolean forward)
    {
        ChainMode[] values = values();
        int step = forward ? 1 : values.length - 1;

        return values[(this.ordinal() + step) % values.length];
    }

    public static ChainMode byId(String id)
    {
        for (ChainMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return NORMAL;
    }
}
