package com.filipmikolajzeglen.cqrs.core

import org.slf4j.MDC
import spock.lang.Specification

import static com.filipmikolajzeglen.cqrs.core.ExecutionContextSpec.*

class ExecutionPolicySpec extends Specification {
   def contexts = new ExecutionContextProvider(MdcContext.of(ORIGIN))
   def events = []
   def previous = MDC.getCopyOfContextMap()
   def audit = { ctx, operation ->
      assert ctx.is(contexts.current())
      assert ctx.find(ORIGIN).orElse(null) == MDC.get('origin')
      events << [operation.class.simpleName, MDC.get('origin')]
   } as ExecutionPolicy
   def rule = ExecutionPolicy.forOperation(ReadQuery) { ctx, query ->
      if (ctx.find(ORIGIN).orElse(null) != 'allowed') throw new SecurityException('denied')
   }
   def registry = new DispatcherRegistry([], [], { it.class }, contexts, [audit, rule])
   def inner = new DispatcherDecorator(registry, [{ cmd, next ->
      events << 'command'
      next.invoke()
   } as CommandInterceptor], [])
   def dispatcher = new DispatcherDecorator(inner, [], [{ query, strategy, next ->
      events << 'query'
      next.invoke(strategy)
   } as QueryInterceptor])
   def scope = ExecutionContext.empty().with(ORIGIN, 'parent')
   def read = new ReadQuery(work: { ctx -> ctx.require(ORIGIN) })

   def cleanup() {
      MDC.setContextMap(previous ?: [:])
   }

   def 'one check per operation even across decorators, scoped children and injected dispatchers'() {
      given:
      def command = new WorkCommand(work: { ctx ->
         assert ctx.with(ORIGIN, 'allowed').perform(read, ResultStrategy.single()) == 'allowed'
         assert MDC.get('origin') == 'parent'
         dispatcher.execute(new WorkCommand(work: { MDC.get('origin') }))
      })

      expect:
      dispatcher.withContext(scope).execute(command) == 'parent'
      events == [['WorkCommand', 'parent'], 'command', ['ReadQuery', 'allowed'], 'query', ['WorkCommand', 'parent'], 'command']
   }

   def 'missing execution metadata cannot be replaced by external MDC and denial precedes all interceptors'() {
      given:
      MDC.put('origin', 'allowed')

      when:
      dispatcher.perform(read, ResultStrategy.single())

      then:
      thrown(SecurityException)
      events == [['ReadQuery', null]]
      MDC.get('origin') == 'allowed'

      when:
      registry.withContext(scope).perform(read, ResultStrategy.single())

      then:
      thrown(SecurityException)
      events.last() == ['ReadQuery', 'parent']
      MDC.get('origin') == 'allowed'
      registry.execute(new WorkCommand(work: { 'success' })) == 'success'
   }

   def 'typed command denial short-circuits subsequent checks and the executor'() {
      given:
      def command = new WorkCommand(work: { throw new AssertionError() })
      def rule = ExecutionPolicy.forOperation(WorkCommand) { ctx, cmd ->
         assert cmd.is(command)
         throw new IllegalStateException('blocked')
      }
      def direct = new DispatcherRegistry([], [], { it.class }, contexts, [rule, audit])

      when:
      direct.withContext(scope).execute(command)

      then:
      def failure = thrown(IllegalStateException)
      failure.message == 'blocked'
      events.isEmpty()
      contexts.current().find(ORIGIN).empty
      MDC.get('origin') == null
   }

   def 'a query policy is already inside the query guard'() {
      given:
      def rule = ExecutionPolicy.forOperation(ReadQuery) { ctx, query ->
         dispatcher.execute(new WorkCommand(work: { 'unexpected' }))
      }
      def direct = new DispatcherRegistry([], [], { it.class }, contexts, [rule])

      when:
      direct.perform(read, ResultStrategy.single())

      then:
      thrown(CommandInQueryException)
      events.isEmpty()
   }

   def 're-entering a dispatcher from an independent registry uses the right MDC owner'() {
      given:
      def other = new DispatcherRegistry([], [], { it.class }, new ExecutionContextProvider(MdcContext.of(ORIGIN)))
      def nested = new WorkCommand(work: {
         assert MDC.get('origin') == 'foreign'
         assert dispatcher.execute(new WorkCommand(work: { MDC.get('origin') })) == 'parent'
         MDC.get('origin')
      })

      expect:
      dispatcher.withContext(scope).execute(new WorkCommand(work: {
         assert other.withContext(scope.with(ORIGIN, 'foreign')).execute(nested) == 'foreign'
         MDC.get('origin')
      })) == 'parent'
      MDC.get('origin') == null
   }

   def 'a delivery rule sees the replacement context and denial restores the caller before any interceptor'() {
      given:
      def executor = new ScopedCommandExecutorSpec.DeliveryCommandExecutor()
      def reject = { ctx, operation ->
         throw new SecurityException(ctx.require(ORIGIN))
      } as ExecutionPolicy
      def direct = new DispatcherRegistry([executor], [], { it.class }, contexts, [audit, reject])
      def decorated = new DispatcherDecorator(direct, [{ cmd, next -> throw new AssertionError() } as CommandInterceptor], [])
      def command = new ScopedCommandExecutorSpec.DeliveryCommand(origin: 'delivery')

      when:
      contexts.runWith(scope) {
         try {
            decorated.execute(command)
         } finally {
            assert MDC.get('origin') == 'parent'
            assert contexts.current().is(scope)
         }
      }

      then:
      def failure = thrown(SecurityException)
      failure.message == 'delivery'
      events == [['DeliveryCommand', 'delivery']]
      executor.resolutions == 1
      MDC.get('origin') == null
   }
}
