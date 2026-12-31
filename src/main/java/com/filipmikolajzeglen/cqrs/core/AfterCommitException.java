package com.filipmikolajzeglen.cqrs.core;

/** The database transaction has committed. Retrying the whole command may duplicate its writes. */
public final class AfterCommitException extends RuntimeException
{
   AfterCommitException(Exception cause)
   {
      super("The transaction committed but an after-commit action failed", cause);
   }
}
