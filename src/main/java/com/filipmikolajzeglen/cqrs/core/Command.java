package com.filipmikolajzeglen.cqrs.core;

/**
 * Marker class for all commands in the CQRS pattern.
 * Used to indicate a command that can be executed by a {@link CommandExecutor}.
 *
 * @param <TYPE> the result type returned by the command executor
 */
public abstract class Command<TYPE> implements Operation
{
}
