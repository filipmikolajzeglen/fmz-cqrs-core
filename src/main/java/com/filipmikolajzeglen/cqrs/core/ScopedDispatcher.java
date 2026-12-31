package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

/** Install the snapshot at invocation time, before the outermost interceptor. */
record ScopedDispatcher(Dispatcher delegate, ExecutionContext executionContext) implements Dispatcher
{
   ScopedDispatcher
   {
      Objects.requireNonNull(executionContext, "executionContext");
   }

   @Override
   public ExecutionContextProvider contexts()
   {
      return delegate.contexts();
   }

   @Override
   public Dispatcher withContext(ExecutionContext context)
   {
      return delegate.withContext(context);
   }

   @Override
   public <C extends Command<? extends T>, T> T execute(C command)
   {
      return contexts().callWith(executionContext, () -> delegate.execute(command));
   }

   @Override
   public <Q extends Query<? extends T>, T, R> R perform(Q query, ResultStrategy<T, R> strategy)
   {
      return contexts().callWith(executionContext, () -> delegate.perform(query, strategy));
   }

   @Override
   public void afterCommit(Runnable action)
   {
      contexts().runWith(executionContext, () -> delegate.afterCommit(action));
   }
}
