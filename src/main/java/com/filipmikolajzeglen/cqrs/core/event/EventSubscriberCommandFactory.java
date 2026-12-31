package com.filipmikolajzeglen.cqrs.core.event;

import com.filipmikolajzeglen.cqrs.core.Command;

/** Maps a received event to one local command without performing I/O. */
@FunctionalInterface
public interface EventSubscriberCommandFactory<E extends Event>
{
   Command<?> create(E event);
}
