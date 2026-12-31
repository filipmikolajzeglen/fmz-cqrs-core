package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class ScopedCommandExecutorSpec extends Specification {
   static final ContextKey<String> ORIGIN = ContextKey.of('origin', String)
   static class DeliveryCommand extends Command<String> {
      String origin
      Closure work
   }

   static class DeliveryCommandExecutor implements ScopedCommandExecutor<DeliveryCommand, String> {
      int resolutions

      ExecutionContext executionContext(DeliveryCommand delivery) {
         resolutions++
         if (delivery.origin == 'invalid') throw new IllegalArgumentException('bad delivery')
         delivery.origin == null ? ExecutionContext.empty() : ExecutionContext.empty().with(ORIGIN, delivery.origin)
      }

      String execute(AutonomousCommandContext context, DeliveryCommand command) {
         command.work(context)
      }
   }

   static class GuardQuery extends AutonomousQuery<String> {
      Dispatcher dispatcher
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<String, R> strategy) {
         strategy.expandSingle(dispatcher.execute(new DeliveryCommand(origin: 'invalid')))
      }
   }

   def 'replacement surrounds all decorators once and restores the parent even after failure, bound=#bound'() {
      given:
      def executor = new DeliveryCommandExecutor()
      def registration = bound ? OperationRegistration.command(DeliveryCommand, executor) : executor
      def registry = new DispatcherRegistry([registration], [])
      def trace = []
      def interceptor = { op, next ->
         trace << registry.executionContext().find(ORIGIN).orElse('empty')
         next.invoke()
      } as CommandInterceptor
      def dispatcher = new DispatcherDecorator(new DispatcherDecorator(registry, [interceptor], []), [interceptor], [])
      def parent = ExecutionContext.empty().with(ORIGIN, 'caller')
      def outer = new DeliveryCommand(origin: 'outer', work: { context ->
         assert context.execute(new DeliveryCommand(work: { nested ->
            nested.find(ORIGIN).orElse('empty')
         })) == 'empty'
         assert context.require(ORIGIN) == 'outer'
         throw new IllegalStateException('stop')
      })

      when:
      registry.contexts().runWith(parent) {
         try {
            dispatcher.execute(outer)
         } finally {
            assert registry.executionContext().is(parent)
         }
      }

      then:
      thrown(IllegalStateException)
      trace == ['outer', 'outer', 'empty', 'empty']
      executor.resolutions == 2
      registry.executionContext().find(ORIGIN).empty

      when:
      dispatcher.execute(new DeliveryCommand(origin: 'invalid'))

      then:
      thrown(IllegalArgumentException)
      trace.size() == 4
      registry.executionContext().find(ORIGIN).empty
      executor.resolutions == 3

      when:
      dispatcher.perform(new GuardQuery(dispatcher: dispatcher), ResultStrategy.single())

      then:
      thrown(CommandInQueryException)
      executor.resolutions == 3
      registry.execute(new DeliveryCommand(origin: 'plain', work: { it.require(ORIGIN) })) == 'plain'

      where:
      bound << [false, true]
   }
}
