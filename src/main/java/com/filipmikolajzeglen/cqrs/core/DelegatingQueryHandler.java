package com.filipmikolajzeglen.cqrs.core;

/**
 * A query handler that dispatches another query through the same interceptor chain.
 * The context is supplied per invocation, after the registry and its decorators have been built.
 */
public interface DelegatingQueryHandler<Q extends Query<? extends T>, T> extends QueryHandler<Q, T>
{
   <R> R handle(AutonomousQueryContext context, Q query, ResultStrategy<T, R> strategy);

   @Override
   default <R> R handle(Q query, ResultStrategy<T, R> strategy)
   {
      throw new IllegalStateException("A delegating handler must be invoked through the dispatcher");
   }
}
