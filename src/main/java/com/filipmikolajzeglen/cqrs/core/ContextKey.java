package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

/** A named, typed execution attribute. Use a constant and immutable values. */
public record ContextKey<T>(String name, Class<T> type, boolean includeAfterCommit)
{
   public ContextKey
   {
      if (name == null || name.isBlank())
      {
         throw new IllegalArgumentException("Expected a non-blank context key");
      }
      if (Objects.requireNonNull(type, "type").isPrimitive())
      {
         throw new IllegalArgumentException("Use a reference type for " + name);
      }
   }

   /** Local to the synchronous execution. */
   public static <T> ContextKey<T> of(String name, Class<T> type)
   {
      return new ContextKey<>(name, type, false);
   }

   /** Also make this attribute available to callbacks registered in the current scope. */
   public static <T> ContextKey<T> forAfterCommit(String name, Class<T> type)
   {
      return new ContextKey<>(name, type, true);
   }
}
