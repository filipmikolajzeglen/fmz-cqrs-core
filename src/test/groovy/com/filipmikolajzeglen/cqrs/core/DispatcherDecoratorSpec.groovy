package com.filipmikolajzeglen.cqrs.core

import nl.altindag.log.LogCaptor
import spock.lang.Specification

class DispatcherDecoratorSpec extends Specification {

   def "should log execution of command"() {
      given:
      def logCaptor = LogCaptor.forClass(LoggingCommandInterceptor)
      def registration = new DummyEntityCreateCommandExecutor()
      def dispatcher = new DispatcherDecorator(new DispatcherRegistry([registration], []), [new LoggingCommandInterceptor()], [])
      def command = new DummyEntityCreateCommand(name: "Test Entity")

      when:
      dispatcher.execute(command)

      then:
      logCaptor.infoLogs.any {
         it.contains("Executing command 'class com.filipmikolajzeglen.cqrs.core.DummyEntityCreateCommand'")
      }
   }

   def "should log execution of query"() {
      given:
      def logCaptor = LogCaptor.forClass(LoggingQueryInterceptor)
      def registration = new DummyEntityQueryPerformer()
      def dispatcher = new DispatcherDecorator(new DispatcherRegistry([], [registration]), [], [new LoggingQueryInterceptor()])
      def query = new DummyEntityQuery(name: "Test Entity 1")

      when:
      dispatcher.perform(query, ResultStrategy.single())

      then:
      logCaptor.infoLogs.any {
         it.contains("Performing query 'class com.filipmikolajzeglen.cqrs.core.DummyEntityQuery'")
      }
   }

   def "should invoke next command in chain"() {
      given:
      def interceptor = new TransactionalCommandInterceptor(new ExecutionContextProvider())
      def command = Stub(Command)
      def invocation = Mock(CommandInvocation)

      when:
      def result = interceptor.intercept(command, invocation)

      then:
      1 * invocation.invoke() >> "OK"
      result == "OK"
   }

   def "should invoke next query in chain"() {
      given:
      def interceptor = new TransactionalQueryInterceptor()
      def query = Stub(Query)
      def invocation = Mock(QueryInvocation)
      def pagination = ResultStrategy.single()

      when:
      def result = interceptor.intercept(query, pagination, invocation)

      then:
      1 * invocation.invoke(pagination) >> "OK"
      result == "OK"
   }

   static class InnerCommand extends AutonomousCommand<String> {
      protected String execute(AutonomousCommandContext context) {
         return context.perform(new ParentReadQuery(), ResultStrategy.single())
      }
   }

   static class OuterCommand extends AutonomousCommand<String> {
      protected String execute(AutonomousCommandContext context) {
         return context.execute(new InnerCommand())
      }
   }

   static class ParentReadQuery extends AutonomousQuery<String> {
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<String, R> strategy) {
         return context.perform(new ChildReadQuery(), strategy)
      }
   }

   static class ChildReadQuery extends AutonomousQuery<String> {
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<String, R> strategy) {
         return strategy.expandSingle('done')
      }
   }

   def "each nested operation traverses all decorators exactly once in stack order"() {
      given:
      def log = []
      def command = { op, next ->
         log << op.class.simpleName
         try { next.invoke() } finally { log << '-' + op.class.simpleName }
      } as CommandInterceptor
      def query = { op, strategy, next ->
         log << op.class.simpleName
         try { next.invoke(strategy) } finally { log << '-' + op.class.simpleName }
      } as QueryInterceptor
      def inner = new DispatcherDecorator(new DispatcherRegistry([], []), [], [query])
      def dispatcher = new DispatcherDecorator(inner, [command], [])

      expect:
      dispatcher.execute(new OuterCommand()) == 'done'
      log == ['OuterCommand', 'InnerCommand', 'ParentReadQuery', 'ChildReadQuery', '-ChildReadQuery', '-ParentReadQuery', '-InnerCommand', '-OuterCommand']
   }

   def "a guard can reject a nested command and propagate the failure"() {
      given:
      def guard = { op, next ->
         if (op instanceof InnerCommand) throw new IllegalStateException('blocked')
         next.invoke()
      } as CommandInterceptor
      def registry = new DispatcherRegistry([], [])
      def dispatcher = new DispatcherDecorator(registry, [guard], [])

      when:
      dispatcher.execute(new OuterCommand())

      then:
      def e = thrown(IllegalStateException)
      e.message == 'blocked'
      registry.execute(new OuterCommand()) == 'done'
   }
}
