package com.filipmikolajzeglen.cqrs.core;

/**
 * An entry point that replaces the caller's metadata before command interceptors run.
 * Resolve only from the incoming command. The dispatcher restores the caller on every exit.
 */
public interface ScopedCommandExecutor<C extends Command<? extends T>, T> extends DelegatingCommandExecutor<C, T>
{
   ExecutionContext executionContext(C command);
}
