package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;
import java.util.function.BiConsumer;

/** Check each dispatch in its effective context before interceptors. Throw to reject the operation. */
@FunctionalInterface
public interface ExecutionPolicy
{
   void check(ExecutionContext context, Operation operation);

   /** Apply a typed rule only to instances of the given command or query type. */
   static <T extends Operation> ExecutionPolicy forOperation(Class<T> type, BiConsumer<ExecutionContext, T> rule)
   {
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(rule, "rule");
      return (context, operation) -> {
         if (type.isInstance(operation))
         {
            rule.accept(context, type.cast(operation));
         }
      };
   }
}
