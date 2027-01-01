package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

/**
 * Explicit keys for lambdas, proxies and adapters whose operation type is erased.
 * Register the returned registration in place of its delegate.
 */
public final class OperationRegistration
{
   private OperationRegistration()
   {
   }

   public static <T, C extends Command<T>> CommandExecutor<C, T> command(Class<C> type, CommandExecutor<C, T> executor)
   {
      Objects.requireNonNull(type);
      Objects.requireNonNull(executor);
      if (executor instanceof ScopedCommandExecutor<C, T> scoped)
      {
         return new BoundScopedCommand<>(type, scoped);
      }
      if (executor instanceof DelegatingCommandExecutor<C, T> delegating)
      {
         return new BoundDelegatingCommand<>(type, delegating);
      }
      return new BoundCommand<>(type, executor);
   }

   public static <T, Q extends Query<T>> QueryPerformer<Q, T> query(Class<Q> type, QueryPerformer<Q, T> performer)
   {
      Objects.requireNonNull(type);
      Objects.requireNonNull(performer);
      if (performer instanceof DelegatingQueryPerformer<Q, T> delegating)
      {
         return new BoundDelegatingQuery<>(type, delegating);
      }
      return new BoundQuery<>(type, performer);
   }

   /** Resolve an annotated implementation with the same generic lookup as the dispatcher. */
   public static Class<? extends Operation> operationType(Class<?> implementation)
   {
      boolean command = CommandExecutor.class.isAssignableFrom(implementation);
      if (command == QueryPerformer.class.isAssignableFrom(implementation))
      {
         throw new IllegalArgumentException("Expected one executor or performer contract on " + implementation.getName());
      }
      var contract = command ? CommandExecutor.class : QueryPerformer.class;
      var key = OperationRegistry.resolve(implementation, contract, java.util.Map.of());
      if (key == null || !(command ? Command.class : Query.class).isAssignableFrom(key))
      {
         throw new IllegalArgumentException("Missing concrete operation type on " + implementation.getName());
      }
      return key.asSubclass(Operation.class);
   }

   interface Bound
   {
      Class<?> type();
   }

   private record BoundScopedCommand<C extends Command<T>, T>(Class<C> type, ScopedCommandExecutor<C, T> delegate)
         implements Bound, ScopedCommandExecutor<C, T>
   {
      @Override
      public ExecutionContext executionContext(C command)
      {
         return delegate.executionContext(command);
      }

      @Override
      public T execute(AutonomousCommandContext context, C command)
      {
         return delegate.execute(context, command);
      }
   }

   private record BoundDelegatingCommand<C extends Command<T>, T>(Class<C> type, DelegatingCommandExecutor<C, T> delegate)
         implements Bound, DelegatingCommandExecutor<C, T>
   {
      @Override
      public T execute(AutonomousCommandContext context, C command)
      {
         return delegate.execute(context, command);
      }
   }

   private record BoundCommand<C extends Command<T>, T>(Class<C> type, CommandExecutor<C, T> delegate)
         implements Bound, CommandExecutor<C, T>
   {
      @Override
      public T execute(C command)
      {
         return delegate.execute(command);
      }
   }

   private record BoundDelegatingQuery<Q extends Query<T>, T>(Class<Q> type, DelegatingQueryPerformer<Q, T> delegate)
         implements Bound, DelegatingQueryPerformer<Q, T>
   {
      @Override
      public <R> R perform(AutonomousQueryContext context, Q query, ResultStrategy<T, R> strategy)
      {
         return delegate.perform(context, query, strategy);
      }
   }

   private record BoundQuery<Q extends Query<T>, T>(Class<Q> type, QueryPerformer<Q, T> delegate)
         implements Bound, QueryPerformer<Q, T>
   {
      @Override
      public <R> R perform(Q query, ResultStrategy<T, R> strategy)
      {
         return delegate.perform(query, strategy);
      }
   }
}
