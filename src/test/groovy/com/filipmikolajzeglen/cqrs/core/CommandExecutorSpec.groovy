package com.filipmikolajzeglen.cqrs.core


import spock.lang.Specification

class CommandExecutorSpec extends Specification {

   def "should execute command and return expected result"() {
      given:
      def command = new DummyEntityCreateCommand(name: "Test Entity", flag: true)
      def executor = new DummyEntityCreateCommandExecutor()

      when:
      def result = executor.execute(command)

      then:
      result != null
      result.name == "Test Entity"
      result.flag
   }

}
