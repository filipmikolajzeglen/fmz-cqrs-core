package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

/**
 * Explicit keys for lambdas, proxies and adapters whose operation type is erased.
 * Register the returned handler in place of its delegate.
 */
public final class HandlerRegistration
{
   private HandlerRegistration()
   {
   }

   public static <T, C extends Command<T>> CommandHandler<C, T> command(Class<C> type, CommandHandler<C, T> handler)
   {
      return new BoundCommand<>(Objects.requireNonNull(type), Objects.requireNonNull(handler));
   }

   public static <T, Q extends Query<T>> QueryHandler<Q, T> query(Class<Q> type, QueryHandler<Q, T> handler)
   {
      return new BoundQuery<>(Objects.requireNonNull(type), Objects.requireNonNull(handler));
   }

   interface Bound
   {
      Class<?> type();
   }

   private record BoundCommand<C extends Command<T>, T>(Class<C> type, CommandHandler<C, T> delegate)
         implements Bound, CommandHandler<C, T>
   {
      @Override
      public T handle(C command)
      {
         return delegate.handle(command);
      }
   }

   private record BoundQuery<Q extends Query<T>, T>(Class<Q> type, QueryHandler<Q, T> delegate)
         implements Bound, QueryHandler<Q, T>
   {
      @Override
      public <R> R handle(Q query, ResultStrategy<T, R> strategy)
      {
         return delegate.handle(query, strategy);
      }
   }
}
