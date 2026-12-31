package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;
import java.util.function.Supplier;

/** Shared by one dispatcher and its collaborators. Every scope belongs to its calling thread. */
public final class ExecutionContextProvider
{
   private final ThreadLocal<ExecutionContext> active = new ThreadLocal<>();
   private final MdcContext mdc;

   public ExecutionContextProvider()
   {
      this(MdcContext.of());
   }

   public ExecutionContextProvider(MdcContext mdc)
   {
      this.mdc = Objects.requireNonNull(mdc, "mdc");
   }

   public ExecutionContext current()
   {
      var context = active.get();
      return context == null ? ExecutionContext.empty() : context;
   }

   /** Install exactly the supplied snapshot, restoring the caller's scope on every exit. */
   public <R> R callWith(ExecutionContext context, Supplier<R> action)
   {
      Objects.requireNonNull(context, "context");
      Objects.requireNonNull(action, "action");
      var previous = active.get();
      active.set(context);
      try
      {
         return mdc.callWith(context, action);
      }
      finally
      {
         if (previous == null)
         {
            active.remove();
         }
         else
         {
            active.set(previous);
         }
      }
   }

   public void runWith(ExecutionContext context, Runnable action)
   {
      callWith(context, () -> {
         action.run();
         return null;
      });
   }

   // Another dispatcher may own the same MDC names on this thread. Reapply our own snapshot.
   <R> R callInCurrentScope(Supplier<R> action)
   {
      return mdc.callWith(current(), action);
   }

   Runnable captureAfterCommit(Runnable action)
   {
      var snapshot = current().forAfterCommit();
      return () -> runWith(snapshot, action);
   }
}
