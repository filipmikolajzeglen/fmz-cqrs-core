package com.filipmikolajzeglen.cqrs.core

import org.slf4j.MDC
import spock.lang.Specification

import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

import static com.filipmikolajzeglen.cqrs.core.ExecutionContextSpec.*

class MdcContextSpec extends Specification {
   def contexts = new ExecutionContextProvider(MdcContext.of(CORRELATION).with(ORIGIN, 'source'))
   def scope = ExecutionContext.empty().with(CORRELATION, UUID.randomUUID()).with(ORIGIN, 'outer')
   def previous = MDC.getCopyOfContextMap()

   def setup() {
      MDC.put('source', 'caller')
      MDC.put('trace', 'unmanaged')
   }

   def cleanup() {
      MDC.setContextMap(previous ?: [:])
   }

   def 'the default provider never takes ownership of MDC fields'() {
      expect:
      new ExecutionContextProvider().callWith(scope) {
         MDC.get('source') == 'caller' && MDC.get('correlation') == null
      }
   }

   def 'nested scopes override or mask managed fields, restore on failure and leave other fields alone'() {
      given:
      def token = ContextKey.of('token', String)
      def caller = MDC.getCopyOfContextMap()

      when:
      contexts.runWith(scope.with(token, 'secret')) {
         assert MDC.get('source') == 'outer'
         assert MDC.get('correlation') == scope.require(CORRELATION).toString()
         assert MDC.get('token') == null
         assert MDC.get('origin') == null
         contexts.runWith(ExecutionContext.empty()) {
            assert MDC.get('trace') == 'unmanaged'
            assert MDC.get('source') == null
            assert MDC.get('correlation') == null
            MDC.put('trace', 'updated')
         }
         assert MDC.get('source') == 'outer'
         contexts.runWith(scope.with(ORIGIN, 'inner')) {
            assert MDC.get('source') == 'inner'
            throw new IllegalStateException()
         }
      }

      then:
      thrown(IllegalStateException)
      MDC.getCopyOfContextMap() == caller + [trace: 'updated']
      contexts.current().is(ExecutionContext.empty())
   }

   def 'a failed installation restores the fields already installed and the active context'() {
      given:
      def invalid = ExecutionContext.empty().with(CORRELATION, UUID.randomUUID()).with(ContextKey.of('origin', Long), 2L)
      def caller = MDC.getCopyOfContextMap()

      when:
      contexts.runWith(invalid) { throw new AssertionError() }

      then:
      thrown(IllegalArgumentException)
      MDC.getCopyOfContextMap() == caller
      contexts.current().is(ExecutionContext.empty())
   }

   def 'MDC rendering keeps bounded single-line values and never changes the policy input'() {
      given:
      def raw = 'ab\n\r\t\u001b\u2028\u2029' + ('x' * 247) + '\ud83d\ude00tail'

      expect:
      contexts.callWith(scope.with(ORIGIN, raw)) {
         assert contexts.current().require(ORIGIN) == raw
         MDC.get('source') == 'ab      ' + ('x' * 247)
      }
   }

   def 'invalid field names, duplicate mappings and arbitrary object rendering are rejected'() {
      when:
      config()

      then:
      thrown(IllegalArgumentException)

      where:
      config << [
         { MdcContext.of(ContextKey.of('bad name', String)) },
         { MdcContext.of(ORIGIN).with(CORRELATION, 'origin') },
         { MdcContext.of(ORIGIN).with(ContextKey.of('origin', Long), 'other') },
         { MdcContext.of(ContextKey.of('credentials', Object)) }
      ]
   }

   def 'afterCommit sees only selected callback attributes and restores its own caller on failure'() {
      given:
      def callback = contexts.callWith(scope) {
         contexts.captureAfterCommit {
            assert MDC.get('correlation') == scope.require(CORRELATION).toString()
            assert MDC.get('source') == null
            throw new IllegalStateException()
         }
      }

      when:
      callback.run()

      then:
      thrown(IllegalStateException)
      MDC.get('source') == 'caller'
      MDC.get('correlation') == null
   }

   def 'concurrent calls isolate their fields and leave reused worker threads clean'() {
      given:
      def pool = Executors.newFixedThreadPool(2)
      def barrier = new CyclicBarrier(2)
      def futures = ['left', 'right'].collect { label ->
         pool.submit({
            contexts.runWith(scope.with(ORIGIN, label)) {
               barrier.await(5, TimeUnit.SECONDS)
               assert MDC.get('source') == label
               assert MDC.get('trace') == null
            }
            MDC.getCopyOfContextMap() ?: [:]
         } as Callable)
      }

      expect:
      futures.collect { it.get(10, TimeUnit.SECONDS) } == [[:], [:]]

      cleanup:
      pool.shutdownNow()
   }
}
