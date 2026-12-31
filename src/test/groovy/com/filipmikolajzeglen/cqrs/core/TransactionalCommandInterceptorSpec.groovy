package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class TransactionalCommandInterceptorSpec extends Specification {
   static class TestCommand extends Command<String> {}

   static class TestInterceptor extends TransactionalCommandInterceptor {
      TestInterceptor() { super(new ExecutionContextProvider()) }
      boolean marked

      @Override
      protected boolean isRollbackOnly() {
         marked
      }
   }

   def interceptor = new TestInterceptor()
   def failure = new IllegalStateException('nested')

   private String runCommand(Closure<String> body) {
      interceptor.intercept(new TestCommand(), body as CommandInvocation<String>)
   }

   private String recover() {
      try {
         runCommand { throw failure }
      } catch (IllegalStateException ignored) {
         return 'fallback'
      }
   }

   def "a caught exception alone does not force the enclosing transaction to roll back"() {
      expect:
      runCommand { recover() } == 'fallback'
   }

   def "a failure propagated or translated by the outer command is not replaced"() {
      given:
      interceptor.marked = true
      def expected = translate ? new IllegalArgumentException('outer', failure) : failure

      when:
      runCommand {
         try {
            runCommand { throw failure }
         } catch (IllegalStateException ignored) {
            throw expected
         }
      }

      then:
      def error = thrown(RuntimeException)
      error.is(expected)

      where:
      translate << [false, true]
   }

   def "first failure survives a successful sibling and two recovery attempts without double wrapping"() {
      given:
      interceptor.marked = true
      def first = failure
      CommandRollbackException intermediate

      when:
      runCommand {
         try {
            runCommand {
               recover()
               runCommand { 'sibling' }
               failure = new IllegalStateException('another')
               recover()
            }
         } catch (CommandRollbackException ex) {
            intermediate = ex
            return 'ignored'
         }
      }

      then:
      def error = thrown(CommandRollbackException)
      error.is(intermediate)
      error.cause.is(first)
      runCommand { 'independent' } == 'independent'
   }
}
