package com.filipmikolajzeglen.cqrs.core;

/**
 * Exception thrown when no registration is found for a command or query.
 */
class UnregisteredOperationException extends RuntimeException
{
   private UnregisteredOperationException(String message)
   {
      super(message);
   }

   static UnregisteredOperationException of(Command<?> command)
   {
      return new UnregisteredOperationException(
            String.format("No executor for command %s", command.getClass()));
   }

   static UnregisteredOperationException of(Query<?> query)
   {
      return new UnregisteredOperationException(
            String.format("No performer for query %s", query.getClass()));
   }
}
