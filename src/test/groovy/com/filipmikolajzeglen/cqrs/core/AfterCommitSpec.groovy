package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class AfterCommitSpec extends Specification {
   static class WorkCommand extends AutonomousCommand<Void> {
      Closure work

      protected Void execute(AutonomousCommandContext context) {
         work(context)
         return null
      }
   }

   static class ReadQuery extends AutonomousQuery<Integer> {
      Closure work

      protected <R> R perform(AutonomousQueryContext context, ResultStrategy<Integer, R> strategy) {
         work()
         return strategy.expandSingle(1)
      }
   }

   static class TestTransactionInterceptor extends TransactionalCommandInterceptor {
      TestTransactionInterceptor(ExecutionContextProvider contexts) { super(contexts) }
      List<Runnable> actions = []

      @Override
      protected void registerAfterCommit(Runnable action) {
         actions << action
      }
   }

   def registry = new DispatcherRegistry([], [])
   def transactions = new TestTransactionInterceptor(registry.contexts())
   def dispatcher = new DispatcherDecorator(new DispatcherDecorator(registry, [transactions], []), [], [])
   def events = []

   def 'no transaction support means rejection, never immediate delivery'() {
      given:
      def interceptors = baseInterceptor ? [new TransactionalCommandInterceptor(registry.contexts())] : []
      def plain = decorated ? new DispatcherDecorator(registry, interceptors, []) : registry

      when:
      plain.execute(new WorkCommand(work: { ctx -> ctx.afterCommit { events << 'unexpected' } }))

      then:
      thrown(IllegalStateException)
      events.empty

      where:
      decorated | baseInterceptor
      false     | false
      true      | false
      true      | true
   }

   def 'decorators pass registration to the active transaction and reject late registrations'() {
      given:
      AutonomousCommandContext captured

      when:
      dispatcher.execute(new WorkCommand(work: { ctx ->
         captured = ctx
         ctx.afterCommit { events << 'done' }
      }))

      then:
      events.empty
      transactions.actions.size() == 1

      when:
      transactions.actions.first().run()
      captured.afterCommit { events << 'late' }

      then:
      thrown(IllegalStateException)
      events == ['done']
      transactions.actions.size() == 1
   }

   def 'a nested query cannot schedule work via #route'() {
      given:
      def action = { events << 'forbidden' } as Runnable

      when:
      dispatcher.execute(new WorkCommand(work: { ctx ->
         ctx.perform(new ReadQuery(work: {
            switch (route) {
               case 'command context': ctx.afterCommit(action); break
               case 'dispatcher': dispatcher.afterCommit(action); break
               case 'injected AfterCommit': transactions.register(action); break
            }
         }), ResultStrategy.single())
      }))

      then:
      def error = thrown(IllegalStateException)
      error.message.contains('ReadQuery')
      transactions.actions.empty
      events.empty

      where:
      route << ['command context', 'dispatcher', 'injected AfterCommit']
   }

   def 'invalid callbacks fail at registration and the failed command releases its scope'() {
      when:
      dispatcher.execute(new WorkCommand(work: { ctx -> ctx.afterCommit(null) }))

      then:
      thrown(NullPointerException)

      when:
      transactions.register { events << 'late' }

      then:
      thrown(IllegalStateException)
      transactions.actions.empty
   }

   def 'each callback installs only its own opted-in keys and restores the thread even after failure'() {
      given:
      def id = ContextKey.forAfterCommit('id', String)
      def local = ContextKey.of('local', String)
      def contexts = dispatcher.contexts()
      def scope = ExecutionContext.empty().with(id, 'outer').with(local, 'private')
      def expected = new IllegalStateException('failed')
      def capture = {
         assert contexts.current().find(local).empty
         events << contexts.current().find(id).orElse('absent')
      }

      when:
      dispatcher.withContext(scope).execute(new WorkCommand(work: { command ->
         command.with(id, 'inner').afterCommit { capture(); throw expected }
         transactions.register(capture as Runnable)
         dispatcher.withContext(ExecutionContext.empty()).afterCommit(capture as Runnable)
      }))
      contexts.runWith(scope.with(id, 'other')) {
         try {
            transactions.actions[0].run()
         } finally {
            assert contexts.current().require(id) == 'other'
            transactions.actions[1].run()
            transactions.actions[2].run()
            assert contexts.current().require(local) == 'private'
         }
      }

      then:
      def failure = thrown(AfterCommitException)
      failure.cause.is(expected)
      events == ['inner', 'outer', 'absent']
      contexts.current().find(id).empty
   }
}
