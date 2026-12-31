package com.filipmikolajzeglen.cqrs.core;

import java.util.List;

/**
 * Decorator for {@link Dispatcher} that applies command and query interceptors.
 */
public class DispatcherDecorator implements Dispatcher
{
   private final Dispatcher dispatcher;
   private final DispatcherRegistry registry;
   private final List<CommandInterceptor> commandInterceptors;
   private final List<QueryInterceptor> queryInterceptors;
   private final AfterCommit afterCommit;

   public DispatcherDecorator(Dispatcher dispatcher,
         List<CommandInterceptor> commandInterceptors,
         List<QueryInterceptor> queryInterceptors)
   {
      this.dispatcher = dispatcher;
      this.registry = dispatcher instanceof DispatcherDecorator inner ? inner.registry
            : dispatcher instanceof DispatcherRegistry direct ? direct : null;
      this.commandInterceptors = List.copyOf(commandInterceptors);
      this.queryInterceptors = List.copyOf(queryInterceptors);
      this.afterCommit = this.commandInterceptors.stream()
            .filter(AfterCommit.class::isInstance)
            .map(AfterCommit.class::cast)
            .findFirst().orElse(dispatcher::afterCommit);
   }

   @Override
   public ExecutionContextProvider contexts()
   {
      return dispatcher.contexts();
   }

   /**
    * Executes the command, applying all registered command interceptors.
    */
   @SuppressWarnings("unchecked")
   @Override
   public <COMMAND extends Command<? extends TYPE>, TYPE> TYPE execute(COMMAND command)
   {
      QueryScope.checkCommand(command);
      if (registry != null)
      {
         return registry.inCommandScope(command, () -> invokeCommandInterceptors((Command<TYPE>) command, 0, this));
      }
      return invokeCommandInterceptors((Command<TYPE>) command, 0, this);
   }

   private <TYPE> TYPE invokeCommandInterceptors(Command<TYPE> command, int index, Dispatcher root)
   {
      if (index >= commandInterceptors.size())
      {
         if (dispatcher instanceof DispatcherDecorator inner)
         {
            return inner.invokeCommandInterceptors(command, 0, root);
         }
         return dispatcher instanceof DispatcherRegistry registry
               ? registry.dispatchCommand(command, root) : dispatcher.execute(command);
      }
      CommandInterceptor interceptor = commandInterceptors.get(index);
      return interceptor.intercept(command, () -> invokeCommandInterceptors(command, index + 1, root));
   }

   @Override
   public void afterCommit(Runnable action)
   {
      afterCommit.register(action);
   }

   /**
    * Performs the query, applying all registered query interceptors.
    */
   @SuppressWarnings("unchecked")
   @Override
   public <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT perform(QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy)
   {
      if (registry != null)
      {
         return registry.inQueryScope(query, () -> invokeQueryInterceptors((Query<TYPE>) query, resultStrategy, 0, this));
      }
      return QueryScope.perform(query, () ->
            invokeQueryInterceptors((Query<TYPE>) query, resultStrategy, 0, this));
   }

   private <TYPE, RESULT> RESULT invokeQueryInterceptors(Query<TYPE> query, ResultStrategy<TYPE, RESULT> resultStrategy,
         int index, Dispatcher root)
   {
      if (index >= queryInterceptors.size())
      {
         if (dispatcher instanceof DispatcherDecorator inner)
         {
            return inner.invokeQueryInterceptors(query, resultStrategy, 0, root);
         }
         return dispatcher instanceof DispatcherRegistry registry
               ? registry.dispatchQuery(query, resultStrategy, root) : dispatcher.perform(query, resultStrategy);
      }
      QueryInterceptor interceptor = queryInterceptors.get(index);
      return interceptor.intercept(query, resultStrategy, p -> invokeQueryInterceptors(query, p, index + 1, root));
   }
}
