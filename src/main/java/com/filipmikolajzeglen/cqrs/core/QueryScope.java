package com.filipmikolajzeglen.cqrs.core;

import java.util.function.Supplier;

/** Shared by the synchronous registry and decorators, independent of transaction state. */
final class QueryScope
{
   private static final ThreadLocal<Class<?>> CURRENT_QUERY = new ThreadLocal<>();

   private QueryScope() {}

   static <R> R perform(Query<?> query, Supplier<R> action)
   {
      Class<?> outer = CURRENT_QUERY.get();
      CURRENT_QUERY.set(query.getClass());
      try
      {
         return action.get();
      }
      finally
      {
         if (outer == null)
         {
            CURRENT_QUERY.remove();
         }
         else
         {
            CURRENT_QUERY.set(outer);
         }
      }
   }

   static void checkAfterCommit()
   {
      Class<?> query = CURRENT_QUERY.get();
      if (query != null)
      {
         throw new IllegalStateException("Cannot register afterCommit while performing query " + query.getName());
      }
   }

   static void checkCommand(Command<?> command)
   {
      Class<?> query = CURRENT_QUERY.get();
      if (query != null)
      {
         throw new CommandInQueryException(query, command.getClass());
      }
   }
}
