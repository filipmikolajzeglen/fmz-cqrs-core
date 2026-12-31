package com.filipmikolajzeglen.cqrs.core;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Default implementation of {@link Dispatcher} that uses operation registries
 * to resolve and execute commands and queries.
 */
@SuppressWarnings("unchecked")
public class DispatcherRegistry implements Dispatcher
{
   private final ExecutionContextProvider contexts;
   private final OperationRegistry<Command<?>, CommandExecutor<?, ?>> commandExecutors;
   private final OperationRegistry<Query<?>, QueryPerformer<?, ?>> queryPerformers;

   public DispatcherRegistry(List<CommandExecutor<?, ?>> commandExecutors, List<QueryPerformer<?, ?>> queryPerformers)
   {
      this(commandExecutors, queryPerformers, Object::getClass);
   }

   /** Resolve metadata against a proxy target class while retaining the actual managed instance. */
   public DispatcherRegistry(List<CommandExecutor<?, ?>> commandExecutors, List<QueryPerformer<?, ?>> queryPerformers,
         Function<Object, Class<?>> targetClass)
   {
      this(commandExecutors, queryPerformers, targetClass, new ExecutionContextProvider());
   }

   public DispatcherRegistry(List<CommandExecutor<?, ?>> commandExecutors, List<QueryPerformer<?, ?>> queryPerformers,
         Function<Object, Class<?>> targetClass, ExecutionContextProvider contexts)
   {
      this.contexts = Objects.requireNonNull(contexts, "contexts");
      this.commandExecutors = new OperationRegistry<>(commandExecutors, Command.class, targetClass);
      this.queryPerformers = new OperationRegistry<>(queryPerformers, Query.class, targetClass);
   }

   @Override
   public ExecutionContextProvider contexts()
   {
      return contexts;
   }

   /**
    * Executes the given command using the appropriate executor or autonomous context.
    */
   @Override
   public <COMMAND extends Command<? extends TYPE>, TYPE> TYPE execute(COMMAND command)
   {
      QueryScope.checkCommand(command);
      return inCommandScope(command, () -> dispatchCommand(command, this));
   }

   <C extends Command<? extends T>, T> T inCommandScope(C command, Supplier<T> invocation)
   {
      if (!(command instanceof AutonomousCommand<?>)
            && commandExecutors.get(command) instanceof ScopedCommandExecutor<?, ?> scoped)
      {
         var snapshot = ((ScopedCommandExecutor<C, T>) scoped).executionContext(command);
         return contexts.callWith(snapshot, invocation);
      }
      return invocation.get();
   }

   <COMMAND extends Command<? extends TYPE>, TYPE> TYPE dispatchCommand(COMMAND command, Dispatcher root)
   {
      QueryScope.checkCommand(command);
      if (command instanceof AutonomousCommand<?>)
      {
         return ((AutonomousCommand<TYPE>) command).execute(new AutonomousCommandContext(root));
      }
      CommandExecutor<COMMAND, TYPE> executor = (CommandExecutor<COMMAND, TYPE>) commandExecutors.get(command);
      if (executor == null)
      {
         throw UnregisteredOperationException.of(command);
      }
      if (executor instanceof DelegatingCommandExecutor<COMMAND, TYPE> delegating)
      {
         return delegating.execute(new AutonomousCommandContext(root), command);
      }
      return executor.execute(command);
   }

   /**
    * Performs the given query using the appropriate performer or autonomous context.
    */
   @Override
   public <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT perform(QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy)
   {
      return QueryScope.perform(query, () -> dispatchQuery(query, resultStrategy, this));
   }

   <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT dispatchQuery(
         QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy, Dispatcher root)
   {
      if (query instanceof AutonomousQuery<?>)
      {
         return ((AutonomousQuery<TYPE>) query).perform(new AutonomousQueryContext(root), resultStrategy);
      }
      QueryPerformer<QUERY, TYPE> performer = (QueryPerformer<QUERY, TYPE>) queryPerformers.get(query);
      if (performer == null)
      {
         throw UnregisteredOperationException.of(query);
      }
      if (performer instanceof DelegatingQueryPerformer<QUERY, TYPE> delegating)
      {
         return delegating.perform(new AutonomousQueryContext(root), query, resultStrategy);
      }
      return performer.perform(query, resultStrategy);
   }
}
