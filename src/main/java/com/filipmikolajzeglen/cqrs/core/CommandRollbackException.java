package com.filipmikolajzeglen.cqrs.core;

/**
 * A command returned normally after a nested command had made the shared
 * transaction rollback-only. The first nested failure is available as the cause.
 */
public final class CommandRollbackException extends RuntimeException
{
   private CommandRollbackException(Class<?> command, Throwable cause)
   {
      super("Cannot complete command " + command.getName()
            + " because a nested command failed and the shared transaction is rollback-only", cause);
   }

   static CommandRollbackException of(Command<?> command, Throwable cause)
   {
      return cause instanceof CommandRollbackException rollback
            ? rollback : new CommandRollbackException(command.getClass(), cause);
   }
}
