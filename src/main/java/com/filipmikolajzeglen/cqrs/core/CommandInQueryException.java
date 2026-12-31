package com.filipmikolajzeglen.cqrs.core;

/** A synchronous FMZ query must not start a command, even through another dispatcher. */
public final class CommandInQueryException extends IllegalStateException
{
   CommandInQueryException(Class<?> queryType, Class<?> commandType)
   {
      super("Cannot execute command " + commandType.getName() + " while performing query " + queryType.getName());
   }
}
