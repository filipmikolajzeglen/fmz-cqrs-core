package com.filipmikolajzeglen.cqrs.core;

import java.util.Objects;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

/** Validate each dispatched operation, including nested operations, before proceeding. */
public final class ValidationInterceptor implements CommandInterceptor, QueryInterceptor
{
   private final Validator validator;

   public ValidationInterceptor(Validator validator)
   {
      this.validator = Objects.requireNonNull(validator, "validator");
   }

   @Override
   public <T> T intercept(Command<T> command, CommandInvocation<T> next)
   {
      validate(command);
      return next.invoke();
   }

   @Override
   public <T, R> R intercept(Query<T> query, ResultStrategy<T, R> strategy, QueryInvocation<T, R> next)
   {
      validate(query);
      return next.invoke(strategy);
   }

   private void validate(Object operation)
   {
      var violations = validator.validate(operation);
      if (!violations.isEmpty())
      {
         throw new ConstraintViolationException(violations);
      }
   }
}
