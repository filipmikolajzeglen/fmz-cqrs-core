package com.filipmikolajzeglen.cqrs.core.event;

import java.util.Objects;
import java.util.UUID;

import com.filipmikolajzeglen.cqrs.core.Command;
import jakarta.validation.Valid;

/** Request durable publication in the caller's transaction. The result is the delivery ID. */
public final class EventPublishCommand extends Command<UUID>
{
   @Valid
   private final Event event;

   private EventPublishCommand(Event event)
   {
      this.event = Objects.requireNonNull(event, "event");
   }

   public static EventPublishCommand of(Event event)
   {
      return new EventPublishCommand(event);
   }

   public Event getEvent()
   {
      return event;
   }
}
