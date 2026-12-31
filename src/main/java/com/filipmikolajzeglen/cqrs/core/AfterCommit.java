package com.filipmikolajzeglen.cqrs.core;

/** Injectable in a command executor. Register work for the current write transaction. */
@FunctionalInterface
public interface AfterCommit
{
   /**
    * Run once after a successful commit. Never run on rollback or without a transaction.
    * Registration requires a transactional command on the current thread.
    */
   void register(Runnable action);
}
