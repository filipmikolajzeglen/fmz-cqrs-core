package com.filipmikolajzeglen.cqrs.core;

import java.util.Optional;

import lombok.RequiredArgsConstructor;

/** Read-only operations and typed metadata for autonomous queries and delegating performers. */
@RequiredArgsConstructor
public class AutonomousQueryContext
{
   final Dispatcher dispatcher;

   public ExecutionContext executionContext()
   {
      return dispatcher.executionContext();
   }

   public <T> Optional<T> find(ContextKey<T> key)
   {
      return executionContext().find(key);
   }

   public <T> T require(ContextKey<T> key)
   {
      return executionContext().require(key);
   }

   /** Bind an override for a nested read. The caller's context remains unchanged. */
   public <T> AutonomousQueryContext with(ContextKey<T> key, T value)
   {
      return new AutonomousQueryContext(dispatcher.withContext(executionContext().with(key, value)));
   }

   public <T, R> R perform(Query<T> query, ResultStrategy<T, R> strategy)
   {
      return dispatcher.perform(query, strategy);
   }
}
