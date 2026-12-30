package com.filipmikolajzeglen.cqrs.core;

class OtherBaseCommandExecutor implements CommandExecutor<OtherBaseCommand, String>
{
   @Override
   public String execute(OtherBaseCommand command)
   {
      return "Handled:" + command.getClass().getSimpleName();
   }
}
