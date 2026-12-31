package com.filipmikolajzeglen.cqrs.core;

import lombok.RequiredArgsConstructor;

/**
 * Context for executing autonomous commands and queries.
 * Provides access to the dispatcher for chaining commands and queries.
 */
@RequiredArgsConstructor
public class AutonomousCommandContext
{
   private final Dispatcher dispatcher;

   /**
    * Executes a command using the dispatcher.
    *
    * @param command the command to execute
    * @param <TYPE> the result type
    * @return the result of the command
    */
   public  <TYPE> TYPE execute(Command<TYPE> command)
   {
      return dispatcher.execute(command);
   }

   /**
    * Run external work synchronously after the shared write transaction commits.
    * Capture immutable values. A failure at that point cannot undo the commit.
    */
   public void afterCommit(Runnable action)
   {
      dispatcher.afterCommit(action);
   }

   /**
    * Performs a query with pagination using the dispatcher.
    *
    * @param query the query to perform
    * @param resultStrategy the pagination strategy
    * @param <TYPE> the element type
    * @param <RESULT> the result type
    * @return the paginated result
    */
   public  <TYPE, RESULT> RESULT perform(Query<TYPE> query, ResultStrategy<TYPE, RESULT> resultStrategy)
   {
      return dispatcher.perform(query, resultStrategy);
   }
}
