package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class QueryScopeSpec extends Specification {
   static class ReadQuery extends AutonomousQuery<Integer> {
      Closure body
      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<Integer, R> strategy) {
         strategy.expandSingle(body(context))
      }
   }

   static class WriteCommand extends AutonomousCommand<Integer> {
      Closure body
      protected Integer execute(AutonomousCommandContext context) {
         body(context)
      }
   }

   static class LookupQuery extends Query<Integer> {}

   static class LookupQueryPerformer implements QueryPerformer<LookupQuery, Integer> {
      Dispatcher dispatcher
      WriteCommand command
      <R> R perform(LookupQuery query, ResultStrategy<Integer, R> strategy) {
         strategy.expandSingle(dispatcher.execute(command))
      }
   }

   def registry = new DispatcherRegistry([], [])
   def writes = 0
   def command = new WriteCommand(body: { ++writes })

   def 'even a plain registry blocks a command from a registered query performer'() {
      given:
      def performer = new LookupQueryPerformer(command: command)
      def raw = new DispatcherRegistry([], [performer])
      performer.dispatcher = raw

      when:
      raw.perform(new LookupQuery(), ResultStrategy.single())

      then:
      def error = thrown(CommandInQueryException)
      error.message.contains('LookupQuery') && error.message.contains('WriteCommand')
      writes == 0
      raw.execute(command) == 1
   }

   def 'a direct command is blocked before command interceptors even through a different dispatcher'() {
      given:
      def calls = []
      def interceptor = { op, next -> calls << op; next.invoke() } as CommandInterceptor
      def guarded = new DispatcherDecorator(registry, [interceptor], [])
      def query = new ReadQuery(body: { guarded.execute(command) })

      when:
      new DispatcherRegistry([], []).perform(query, ResultStrategy.single())

      then:
      thrown(CommandInQueryException)
      calls.empty && writes == 0
      guarded.execute(command) == 1
      calls == [command]
   }

   def 'an outer command cannot lend its write permission or its context to a nested query'() {
      given:
      def outer = new WriteCommand(body: { ctx ->
         ctx.perform(new ReadQuery(body: { ctx.execute(command) }), ResultStrategy.single())
      })

      when:
      registry.execute(outer)

      then:
      thrown(CommandInQueryException)
      writes == 0
   }

   def 'nested reads restore the outer scope after success and exceptions, then the command can write again'() {
      given:
      def outer = new WriteCommand(body: { ctx ->
         def value = ctx.perform(new ReadQuery(body: { read ->
            assert read.perform(new ReadQuery(body: { 10 }), ResultStrategy.single()) == 10
            try {
               read.perform(new ReadQuery(body: { throw new IllegalStateException('nested') }), ResultStrategy.single())
            } catch (IllegalStateException ex) {
               assert ex.message == 'nested'
            }
            try {
               registry.execute(command)
               throw new AssertionError('The outer query lost its guard')
            } catch (CommandInQueryException expected) {
               return 20
            }
         }), ResultStrategy.single())
         assert value == 20
         ctx.execute(command)
      })

      expect:
      registry.execute(outer) == 1
      writes == 1
   }

   def 'the guard includes query interceptors before and after the performer'() {
      given:
      def probe = { q, strategy, next ->
         if (after) next.invoke(strategy)
         registry.execute(command)
      } as QueryInterceptor
      def dispatcher = new DispatcherDecorator(new DispatcherDecorator(registry, [], [probe]), [], [])

      when:
      dispatcher.perform(new ReadQuery(body: { 2 }), ResultStrategy.single())

      then:
      thrown(CommandInQueryException)
      writes == 0
      registry.execute(command) == 1

      where:
      after << [true, false]
   }

   def 'result mapping is still part of the read'() {
      given:
      def strategy = ResultStrategy.single().transformed({ row -> registry.execute(command) })

      when:
      registry.perform(new ReadQuery(body: { 4 }), strategy)

      then:
      thrown(CommandInQueryException)
      writes == 0
   }

   def 'other threads can write during a read and a pooled thread is clean after a failure'() {
      given:
      def pool = Executors.newSingleThreadExecutor()
      def entered = new CountDownLatch(1)
      def release = new CountDownLatch(1)
      def query = new ReadQuery(body: {
         entered.countDown()
         assert release.await(5, TimeUnit.SECONDS)
         registry.execute(command)
      })

      when:
      def result = pool.submit({
         try {
            registry.perform(query, ResultStrategy.single())
            return false
         } catch (CommandInQueryException expected) {
            return true
         }
      } as java.util.concurrent.Callable)
      assert entered.await(5, TimeUnit.SECONDS)
      def independent = registry.execute(command)
      release.countDown()

      then:
      independent == 1
      result.get(5, TimeUnit.SECONDS)
      pool.submit({ registry.execute(command) } as java.util.concurrent.Callable).get(5, TimeUnit.SECONDS) == 2

      cleanup:
      release.countDown()
      pool.shutdownNow()
   }
}
