package com.filipmikolajzeglen.cqrs.core;

class FaultyCommandExecutor implements CommandExecutor<FaultyCommand, DummyEntity>
{
   @Override
   public DummyEntity execute(FaultyCommand command)
   {
      throw new RuntimeException("Simulated executor failure");
   }
}
