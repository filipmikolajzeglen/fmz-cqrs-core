package com.filipmikolajzeglen.cqrs.core;

/** A command handler that issues a nested command through the current dispatcher and its interceptors. */
public interface DelegatingCommandHandler<C extends Command<? extends T>, T> extends CommandHandler<C, T>
{
   T handle(AutonomousCommandContext context, C command);

   @Override
   default T handle(C command)
   {
      throw new IllegalStateException("A delegating handler must be invoked through the dispatcher");
   }
}
