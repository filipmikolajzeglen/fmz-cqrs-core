package com.filipmikolajzeglen.cqrs.core;

/**
 * A query performer that dispatches another query through the same interceptor chain.
 * The context is supplied per invocation, after the registry and its decorators have been built.
 */
public interface DelegatingQueryPerformer<Q extends Query<? extends T>, T> extends QueryPerformer<Q, T>
{
   <R> R perform(AutonomousQueryContext context, Q query, ResultStrategy<T, R> strategy);

   @Override
   default <R> R perform(Q query, ResultStrategy<T, R> strategy)
   {
      throw new IllegalStateException("A delegating performer must be invoked through the dispatcher");
   }
}
