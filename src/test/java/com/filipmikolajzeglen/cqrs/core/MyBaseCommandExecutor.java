package com.filipmikolajzeglen.cqrs.core;

import lombok.ToString;

@ToString
class MyBaseCommandExecutor implements CommandExecutor<MyBaseCommand, String>
{
   @Override
   public String execute(MyBaseCommand command)
   {
      return "Handled:" + command.getClass().getSimpleName();
   }
}
