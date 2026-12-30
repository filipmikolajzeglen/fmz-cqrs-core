package com.filipmikolajzeglen.cqrs.core;

/**
 * Executes a specific type of command.
 *
 * @param <COMMAND> the command type
 * @param <TYPE> the result type returned by the executor
 */
public interface CommandExecutor<COMMAND extends Command<? extends TYPE>, TYPE>
{
   /**
    * Executes the given command.
    *
    * @param command the command to execute
    * @return the result of the command
    */
   TYPE execute(COMMAND command);
}
