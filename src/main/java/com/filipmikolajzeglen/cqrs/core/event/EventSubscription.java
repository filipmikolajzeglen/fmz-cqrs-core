package com.filipmikolajzeglen.cqrs.core.event;

import java.util.Objects;

/** Bind a logical subscriber and a known event type to a local command factory. */
public record EventSubscription<E extends Event>(String subscriberId, Class<E> eventType,
      EventSubscriberCommandFactory<E> factory)
{
   public EventSubscription
   {
      if (subscriberId == null || subscriberId.isBlank() || subscriberId.length() > 200)
      {
         throw new IllegalArgumentException("Expected a non-blank subscriber ID of at most 200 characters");
      }
      Objects.requireNonNull(eventType, "eventType");
      Objects.requireNonNull(factory, "factory");
   }

   public static <E extends Event> EventSubscription<E> of(String subscriberId, Class<E> eventType,
         EventSubscriberCommandFactory<E> factory)
   {
      return new EventSubscription<>(subscriberId, eventType, factory);
   }
}
