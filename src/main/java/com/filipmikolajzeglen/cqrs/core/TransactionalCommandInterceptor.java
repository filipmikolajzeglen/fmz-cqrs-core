package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

/** Tracks nested command failures inside the transaction opened by a framework adapter. */
public class TransactionalCommandInterceptor implements CommandInterceptor, AfterCommit
{
   private final ExecutionContextProvider contexts;

   public TransactionalCommandInterceptor(ExecutionContextProvider contexts)
   {
      this.contexts = Objects.requireNonNull(contexts, "contexts");
   }

   // Keep the cause only for the lifetime of the enclosing synchronous call.
   // The transaction manager decides whether rollback is required.
   private final ThreadLocal<Invocation> current = new ThreadLocal<>();

   private static final class Invocation
   {
      private Throwable nestedFailure;
   }

   @Override
   public <TYPE> TYPE intercept(Command<TYPE> command, CommandInvocation<TYPE> next)
   {
      Invocation parent = current.get();
      Invocation invocation = new Invocation();
      current.set(invocation);
      try
      {
         TYPE result = next.invoke();
         if (invocation.nestedFailure != null && isRollbackOnly())
         {
            throw CommandRollbackException.of(command, invocation.nestedFailure);
         }
         return result;
      }
      catch (Throwable failure)
      {
         if (parent != null && parent.nestedFailure == null)
         {
            parent.nestedFailure = failure;
         }
         throw failure;
      }
      finally
      {
         if (parent == null)
         {
            current.remove();
         }
         else
         {
            current.set(parent);
         }
      }
   }

   @Override
   public void register(Runnable action)
   {
      Objects.requireNonNull(action, "action");
      QueryScope.checkAfterCommit();
      if (current.get() == null)
      {
         throw new IllegalStateException("afterCommit requires an active transactional command");
      }
      registerAfterCommit(contexts.captureAfterCommit(() -> {
         try
         {
            action.run();
         }
         catch (Exception failure)
         {
            throw new AfterCommitException(failure);
         }
      }));
   }

   /** Bind the action to the transaction manager, including when a command joins an existing transaction. */
   protected void registerAfterCommit(Runnable action)
   {
      throw new IllegalStateException("afterCommit requires transaction synchronization support");
   }

   /** Called after a normal return, only if a nested command failed. */
   protected boolean isRollbackOnly()
   {
      return false;
   }
}
