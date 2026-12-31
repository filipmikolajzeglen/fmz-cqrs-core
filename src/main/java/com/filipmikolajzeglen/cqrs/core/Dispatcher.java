package com.filipmikolajzeglen.cqrs.core;

/**
 * Central interface for executing commands and performing queries.
 */
public interface Dispatcher
{
   /** Provider shared by this dispatcher's command and query paths. */
   ExecutionContextProvider contexts();

   default ExecutionContext executionContext()
   {
      return contexts().current();
   }

   /** Bind an exact snapshot to subsequent calls without changing the caller's current context. */
   default Dispatcher withContext(ExecutionContext context)
   {
      return new ScopedDispatcher(this, context);
   }

   /**
    * Executes the given command and returns the result.
    *
    * @param command the command to execute
    * @param <COMMAND> the command type
    * @param <TYPE> the result type
    * @return the result of the command
    */
   <COMMAND extends Command<? extends TYPE>, TYPE> TYPE execute(COMMAND command);

   /**
    * Schedule external work from a transactional command. A dispatcher without
    * transaction support must never fall back to executing the action immediately.
    */
   default void afterCommit(Runnable action)
   {
      throw new IllegalStateException("afterCommit requires a transactional command dispatcher");
   }

   /**
    * Performs the given query with the specified result strategy and returns the result.
    *
    * @param query the query to perform
    * @param resultStrategy the result strategy
    * @param <QUERY> the query type
    * @param <TYPE> the element type
    * @param <RESULT> the result type
    * @return the result
    */
   <QUERY extends Query<? extends TYPE>, TYPE, RESULT> RESULT perform(QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy);
}
