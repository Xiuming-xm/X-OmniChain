package com.xiuming.xomnichain.chain;

public enum BreakOutcome
{

    OK,

    NOT_BREAKABLE,

    UNBREAKABLE,

    TOOL,

    EVENT_CANCELLED,

    NOT_REMOVED,

    ERRORED,

    VANISHED_RESTORED;

    public boolean broke()
    {
        return this == OK || this == VANISHED_RESTORED;
    }
}
