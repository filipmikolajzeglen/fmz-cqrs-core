package com.filipmikolajzeglen.cqrs.core;

/** Command operations in addition to the reads and metadata available to queries. */
public class AutonomousCommandContext extends AutonomousQueryContext
{
   public AutonomousCommandContext(Dispatcher dispatcher)
   {
      super(dispatcher);
   }

   @Override
   public <T> AutonomousCommandContext with(ContextKey<T> key, T value)
   {
      return new AutonomousCommandContext(dispatcher.withContext(executionContext().with(key, value)));
   }

   public <T> T execute(Command<T> command)
   {
      return dispatcher.execute(command);
   }

   /** Run after the shared write transaction commits with the opted-in metadata from registration. */
   public void afterCommit(Runnable action)
   {
      dispatcher.afterCommit(action);
   }
}
