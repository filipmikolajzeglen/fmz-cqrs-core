package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ExecutionContextSpec extends Specification {
   static final ContextKey<String> ORIGIN = ContextKey.of('origin', String)
   static final ContextKey<UUID> CORRELATION = ContextKey.forAfterCommit('correlation', UUID)

   static class WorkCommand extends AutonomousCommand<String> {
      Closure work
      protected String execute(AutonomousCommandContext context) { work(context) }
   }

   static class ReadQuery extends AutonomousQuery<String> {
      Closure work
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<String, R> strategy) {
         strategy.expandSingle(work(context))
      }
   }

   def registry = new DispatcherRegistry([], [])
   def contexts = registry.contexts()
   def events = []
   def commandTrace = { cmd, next ->
      events << contexts.current().find(ORIGIN).orElse('empty')
      next.invoke()
   } as CommandInterceptor
   def queryTrace = { query, strategy, next ->
      events << contexts.current().find(ORIGIN).orElse('empty')
      next.invoke(strategy)
   } as QueryInterceptor
   def dispatcher = new DispatcherDecorator(new DispatcherDecorator(registry, [commandTrace], []), [], [queryTrace])
   def initial = ExecutionContext.empty().with(ORIGIN, 'outer').with(CORRELATION, UUID.randomUUID())
   def read = new ReadQuery(work: { ctx -> ctx.require(ORIGIN) })

   def 'snapshots are immutable, typed, empty by default and do not expose values in logs'() {
      given:
      def same = ContextKey.of('origin', String)
      def next = initial.with(same, 'confidential')

      expect:
      ExecutionContext.empty().find(same).empty
      initial.require(ORIGIN) == 'outer'
      next.require(ORIGIN) == 'confidential'
      !next.toString().contains('confidential')
      next.require(CORRELATION) == initial.require(CORRELATION)

      when:
      ExecutionContext.empty().require(ORIGIN)

      then:
      def failure = thrown(NoSuchElementException)
      failure.message.contains('origin')
   }

   def 'invalid keys, incompatible definitions, nulls and raw values are rejected'() {
      when:
      invalid(initial)

      then:
      thrown(error)

      where:
      error                    | invalid
      IllegalArgumentException | { c -> ContextKey.of(' ', String) }
      IllegalArgumentException | { c -> ContextKey.of('number', Integer.TYPE) }
      NullPointerException     | { c -> c.with(ORIGIN, null) }
      ClassCastException       | { c -> c.with(ORIGIN, 5) }
      IllegalArgumentException | { c -> c.find(ContextKey.of('origin', Integer)) }
      IllegalArgumentException | { c -> c.with(ContextKey.of('origin', Integer), 5) }
      IllegalArgumentException | { c -> c.with(ContextKey.forAfterCommit('origin', String), 'exposed') }
   }

   def 'bound calls cover interceptors, commands, nested queries and an injected dispatcher'() {
      given:
      def bound = dispatcher.withContext(initial)
      def inner = new WorkCommand(work: { child ->
         assert child.require(CORRELATION) == initial.require(CORRELATION)
         assert dispatcher.perform(read, ResultStrategy.single()) == 'child'
         child.perform(new ReadQuery(work: { query ->
            assert query.with(ORIGIN, 'leaf').perform(read, ResultStrategy.single()) == 'leaf'
            query.require(ORIGIN)
         }), ResultStrategy.single())
      })
      def outer = new WorkCommand(work: { command ->
         def scoped = command.with(ORIGIN, 'child')
         assert scoped.require(ORIGIN) == 'child'
         assert command.require(ORIGIN) == 'outer'
         assert scoped.execute(inner) == 'child'
         command.perform(read, ResultStrategy.single())
      })

      expect:
      contexts.current().find(ORIGIN).empty
      bound.execute(outer) == 'outer'
      events == ['outer', 'child', 'child', 'child', 'leaf', 'outer']
      contexts.current().find(ORIGIN).empty
      bound.perform(read, ResultStrategy.single()) == 'outer'
      contexts.current().find(ORIGIN).empty
   }

   def 'a failed child restores its parent and a failed root restores the previous caller'() {
      given:
      def failed = new ReadQuery(work: { query ->
         assert query.require(ORIGIN) == 'bad'
         throw new IllegalStateException('failed')
      })
      def outer = new WorkCommand(work: { command ->
         try {
            command.with(ORIGIN, 'bad').perform(failed, ResultStrategy.single())
         } finally {
            assert contexts.current().require(ORIGIN) == 'outer'
         }
      })

      when:
      contexts.runWith(initial.with(ORIGIN, 'caller')) {
         try {
            dispatcher.withContext(initial).execute(outer)
         } finally {
            assert contexts.current().require(ORIGIN) == 'caller'
         }
      }

      then:
      thrown(IllegalStateException)
      contexts.current().find(ORIGIN).empty
   }

   def 'context changes cannot erase a query guard even using an independent dispatcher'() {
      given:
      def other = new DispatcherRegistry([], [])
      def query = new ReadQuery(work: { context ->
         assert other.executionContext().find(ORIGIN).empty
         other.withContext(ExecutionContext.empty()).execute(new WorkCommand(work: { throw new AssertionError() }))
      })

      when:
      dispatcher.withContext(initial).perform(query, ResultStrategy.single())

      then:
      thrown(CommandInQueryException)
      contexts.current().find(ORIGIN).empty
      dispatcher.execute(new WorkCommand(work: { 'allowed' })) == 'allowed'
   }

   def 'a plain registry isolates parallel calls and cleans a reused worker even on failure'() {
      given:
      def pool = Executors.newFixedThreadPool(2)
      def barrier = new CyclicBarrier(2)
      def query = new ReadQuery(work: { context ->
         barrier.await(10, TimeUnit.SECONDS)
         context.require(ORIGIN)
      })

      when:
      def futures = ['A', 'B'].collect { label ->
         pool.submit({
            def bound = registry.withContext(initial.with(ORIGIN, label))
            def answer = bound.perform(query, ResultStrategy.single())
            try {
               bound.execute(new WorkCommand(work: { throw new IllegalStateException('stop') }))
            } catch (IllegalStateException expected) {
               assert expected.message == 'stop'
            }
            assert contexts.current().find(ORIGIN).empty
            return answer
         } as Callable)
      }

      then:
      futures.collect { it.get(15, TimeUnit.SECONDS) } == ['A', 'B']

      cleanup:
      pool?.shutdownNow()
   }
}
