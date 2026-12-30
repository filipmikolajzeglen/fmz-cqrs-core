package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class OperationRegistrySpec extends Specification {

   def "should #testName"(String testName, Command command) {
      given:
      def executor = new MyBaseCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor], Command)

      when:
      def resolved = registry.get(command)

      then:
      resolved != null
      resolved instanceof MyBaseCommandExecutor

      where:
      testName                                                          | command
      'register and retrieve executor for exact command type'            | new MyBaseCommand()
      'fallback to executor for supertype when exact match is not found' | new MyCommand()
   }

   def "should return null for unregistered command type"() {
      given:
      def otherCommand = new OtherCommand()
      def executor = new MyBaseCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor], Command)

      when:
      def resolved = registry.get(otherCommand)

      then:
      resolved == null
   }

   def "should throw exception if executor does not implement proper generic interface"() {
      given:
      def invalidRegistration = new Object() {}

      when:
      new OperationRegistry<Command<?>, Object>([invalidRegistration], Command)

      then:
      def exception = thrown(IllegalArgumentException)
      exception.message =~ "Cannot determine operation type for"
   }

   def "should add executor after first retrieval"() {
      given:
      def myCommand = new MyCommand()
      def executor = new MyBaseCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor], Command)

      expect:
      !registry.registrations.get(MyCommand)

      when:
      def firstRetrieval = registry.get(myCommand)

      then:
      def registeredOperation = registry.registrations.get(MyCommand)
      registeredOperation == firstRetrieval

      and:
      def secondRetrieval = registry.get(myCommand)
      registeredOperation == secondRetrieval
   }

   def "should return null for unregistered command type and not register it"() {
      given:
      def otherCommand = new OtherCommand()
      def executor = new MyBaseCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor], Command)

      when:
      def resolved = registry.get(otherCommand)

      then:
      resolved == null
      !registry.registrations.containsKey(OtherCommand)
   }

   def "should register executors for different command types"() {
      given:
      def myCommand = new MyCommand()
      def otherCommand = new OtherCommand()
      def executor1 = new MyBaseCommandExecutor()
      def executor2 = new OtherBaseCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor1, executor2], Command)

      expect:
      !registry.registrations.containsKey(MyCommand)
      !registry.registrations.containsKey(OtherCommand)

      when:
      def executorForMyCommand = registry.get(myCommand)
      def executorForOtherCommand = registry.get(otherCommand)

      then:
      executorForMyCommand != executorForOtherCommand
      registry.registrations.containsKey(MyCommand)
      registry.registrations.containsKey(OtherCommand)
   }

   def "should extract handled type from parameterized interface"() {
      given:
      def executor = new ParameterizedCommandExecutor()
      def registry = new OperationRegistry<Command, CommandExecutor>([executor], Command)

      when:
      def resolved = registry.get(new ParameterizedCommand())

      then:
      resolved == executor
   }

   static class ParameterizedCommand extends Command<String> {}
   static class ParameterizedCommandExecutor implements CommandExecutor<ParameterizedCommand, String> {
      @Override
      String execute(ParameterizedCommand command) { "ok" }
   }

   static class ChildCommand extends MyCommand {}
   static class GrandchildCommand extends ChildCommand {}
   interface Unrelated<K> {}
   static abstract class GenericExecutor<C extends Command<String>> implements Unrelated<OtherCommand>, CommandExecutor<C, String> {
      String execute(C command) { 'specific' }
   }
   static class Specific extends GenericExecutor<MyCommand> {}
   static class ProxySubclass extends Specific {}

   def "prefer the nearest declared type regardless of registry and cache order"() {
      given:
      def specific = new ProxySubclass()
      def bindings = [new MyBaseCommandExecutor(), specific]
      def registry = new OperationRegistry(reversed ? bindings.reverse() : bindings, Command)

      expect:
      registry.get(new MyBaseCommand()) instanceof MyBaseCommandExecutor
      registry.get(new MyCommand()).is(specific)
      registry.get(new ChildCommand()).is(specific)
      registry.get(new GrandchildCommand()).is(specific)
      registry.get(new OtherCommand()) == null

      where:
      reversed << [true, false]
   }

   def "duplicate #type bindings fail at startup"() {
      when:
      new OperationRegistry([executor, executor], type)

      then:
      def e = thrown(IllegalArgumentException)
      e.message.contains('Duplicate bindings')
      e.message.contains(executor.class.name)

      where:
      type    | executor
      Command | new MyBaseCommandExecutor()
      Query   | new DummyEntityQueryPerformer()
   }

   def "allow erased adapters to supply a concrete key"() {
      given:
      def command = OperationRegistration.command(MyCommand, { 'explicit' } as CommandExecutor)
      def query = OperationRegistration.query(DummyEntityQuery, { q, s -> s.reduceEmpty() } as QueryPerformer)
      def dispatcher = new DispatcherRegistry([command], [query])

      expect:
      dispatcher.execute(new MyCommand()) == 'explicit'
      dispatcher.perform(new DummyEntityQuery(), ResultStrategy.all()) == []
   }

   def "reject unreachable bindings for autonomous operations"() {
      when:
      new DispatcherRegistry([OperationRegistration.command(SelfHandledCommand, { 'dead' } as CommandExecutor)], [])

      then:
      thrown(IllegalArgumentException)
   }

   static class SelfHandledCommand extends AutonomousCommand<String> {
      protected String execute(AutonomousCommandContext context) { 'self' }
   }
}
