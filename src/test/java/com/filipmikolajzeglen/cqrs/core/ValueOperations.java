package com.filipmikolajzeglen.cqrs.core;

import java.util.List;

import com.filipmikolajzeglen.values.Choice;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;

final class ValueOperations
{
   static final class ExportCommand extends AutonomousCommand<List<Boolean>>
   {
      private final Choice<@NotNull Input<Boolean>> active;

      ExportCommand(Choice<Input<Boolean>> active)
      {
         this.active = active;
      }

      @Override
      protected List<Boolean> execute(AutonomousCommandContext context)
      {
         var query = new StatusQuery(active.orDefaultNotNull(Input.of(true)));
         return context.perform(query, ResultStrategy.all());
      }
   }

   static final class StatusQuery extends AutonomousQuery<Boolean>
   {
      private final Input<@NotNull Boolean> active;

      StatusQuery(Input<Boolean> active)
      {
         this.active = active;
      }

      @Override
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<Boolean, R> strategy)
      {
         return strategy.expand(List.of(true, false).stream()
               .filter(value -> !active.isSupplied() || value.equals(active.get()))
               .toList());
      }
   }
}
