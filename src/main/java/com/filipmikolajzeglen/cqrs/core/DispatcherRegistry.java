package com.filipmikolajzeglen.cqrs.core;

import java.util.List;
import java.util.function.Function;

/**
 * Default implementation of {@link Dispatcher} that uses handler registries
 * to resolve and execute commands and queries.
 */
@SuppressWarnings("unchecked")
public class DispatcherRegistry implements Dispatcher
{
   private final HandlerRegistry<Command<?>, CommandHandler<?, ?>> commandHandlers;
   private final HandlerRegistry<Query<?>, QueryHandler<?, ?>> queryHandlers;

   public DispatcherRegistry(List<CommandHandler<?, ?>> commandHandlers, List<QueryHandler<?, ?>> queryHandlers)
   {
      this(commandHandlers, queryHandlers, Object::getClass);
   }

   /** Resolve metadata against a proxy target class while retaining the actual managed handler. */
   public DispatcherRegistry(List<CommandHandler<?, ?>> commandHandlers, List<QueryHandler<?, ?>> queryHandlers,
         Function<Object, Class<?>> targetClass)
   {
      this.commandHandlers = new HandlerRegistry<>(commandHandlers, Command.class, targetClass);
      this.queryHandlers = new HandlerRegistry<>(queryHandlers, Query.class, targetClass);
   }

   /**
    * Executes the given command using the appropriate handler or autonomous context.
    */
   @Override
   public <COMMAND extends Command<? extends TYPE>, TYPE> TYPE execute(COMMAND command)
   {
      return dispatchCommand(command, this);
   }

   <COMMAND extends Command<? extends TYPE>, TYPE> TYPE dispatchCommand(COMMAND command, Dispatcher root)
   {
      if (command instanceof AutonomousCommand<?>)
      {
         return ((AutonomousCommand<TYPE>) command).execute(new AutonomousCommandContext(root));
      }
      CommandHandler<COMMAND, TYPE> handler = (CommandHandler<COMMAND, TYPE>) commandHandlers.get(command);
      if (handler == null)
      {
         throw NoHandlerException.of(command);
      }
      if (handler instanceof DelegatingCommandHandler<COMMAND, TYPE> delegating)
      {
         return delegating.handle(new AutonomousCommandContext(root), command);
      }
      return handler.handle(command);
   }

   /**
    * Performs the given query using the appropriate handler or autonomous context.
    */
   @Override
   public <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT perform(QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy)
   {
      return dispatchQuery(query, resultStrategy, this);
   }

   <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT dispatchQuery(
         QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy, Dispatcher root)
   {
      if (query instanceof AutonomousQuery<?>)
      {
         return ((AutonomousQuery<TYPE>) query).perform(new AutonomousQueryContext(root), resultStrategy);
      }
      QueryHandler<QUERY, TYPE> handler = (QueryHandler<QUERY, TYPE>) queryHandlers.get(query);
      if (handler == null)
      {
         throw NoHandlerException.of(query);
      }
      if (handler instanceof DelegatingQueryHandler<QUERY, TYPE> delegating)
      {
         return delegating.handle(new AutonomousQueryContext(root), query, resultStrategy);
      }
      return handler.handle(query, resultStrategy);
   }
}
