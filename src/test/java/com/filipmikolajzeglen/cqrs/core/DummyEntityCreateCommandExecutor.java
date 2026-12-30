package com.filipmikolajzeglen.cqrs.core;

class DummyEntityCreateCommandExecutor implements CommandExecutor<DummyEntityCreateCommand, DummyEntity>
{
   @Override
   public DummyEntity execute(DummyEntityCreateCommand command)
   {
      return DummyEntity.of(command.id, command.name, command.flag);
   }
}
