package com.filipmikolajzeglen.cqrs.core;

/** A command executor that issues a nested command through the current dispatcher and its interceptors. */
public interface DelegatingCommandExecutor<C extends Command<? extends T>, T> extends CommandExecutor<C, T>
{
   T execute(AutonomousCommandContext context, C command);

   @Override
   default T execute(C command)
   {
      throw new IllegalStateException("A delegating executor must be invoked through the dispatcher");
   }
}
