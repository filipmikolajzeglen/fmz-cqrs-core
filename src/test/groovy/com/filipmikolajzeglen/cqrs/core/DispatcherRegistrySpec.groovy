package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class DispatcherRegistrySpec extends Specification {

   def "should execute command and return expected result"() {
      given:
      def registration = new DummyEntityCreateCommandExecutor()
      def dispatcher = new DispatcherRegistry([registration], [])
      def command = new DummyEntityCreateCommand(name: "Test Entity")

      when:
      def result = dispatcher.execute(command)

      then:
      result != null
      result.name == "Test Entity"
      result.flag
   }

   def "should perform query and return expected result"() {
      given:
      def registration = new DummyEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new DummyEntityQuery(name: "Test Entity 2")

      when:
      def result = dispatcher.perform(query, ResultStrategy.single())

      then:
      result != null
      result.name == "Test Entity 2"
      !result.flag
   }

   def "should throw RuntimeException due to lack of registration for command"() {
      given:
      def registration = new DummyEntityCreateCommandExecutor()
      def dispatcher = new DispatcherRegistry([registration], [])
      def command = new UnhandledDummyEntityCommand()

      when:
      dispatcher.execute(command)

      then:
      def e = thrown(UnregisteredOperationException)
      e.getMessage() == "No executor for command class ${command.getClass().name}"
   }

   def "should throw RuntimeException due to lack of registration for query"() {
      given:
      def registration = new DummyEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new UnhandledDummyEntityQuery()

      when:
      dispatcher.perform(query, ResultStrategy.single())

      then:
      def e = thrown(UnregisteredOperationException)
      e.getMessage() == "No performer for query class ${query.getClass().name}"
   }

   def "should execute autonomous command using AutonomousCommandContext"() {
      given:
      def dispatcher = new DispatcherRegistry([], [])
      def command = new TestAutonomousCommand()

      when:
      def result = dispatcher.execute(command)

      then:
      result == "Executed Autonomous Command"
   }

   def "should perform autonomous query using AutonomousQueryContext"() {
      given:
      def dispatcher = new DispatcherRegistry([], [])
      def query = new TestAutonomousQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.single())

      then:
      result == "Performed Autonomous Query"
   }

   def "should chain autonomous commands and queries inside another autonomous command"() {
      given:
      def dispatcher = new DispatcherRegistry([], [])
      def command = new ChainedAutonomousCommand()

      when:
      def result = dispatcher.execute(command)

      then:
      result == "Main -> SubCommand -> SubQuery"
   }

   def "should chain autonomous queries inside another autonomous query"() {
      given:
      def dispatcher = new DispatcherRegistry([], [])
      def query = new ChainedAutonomousQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.single())

      then:
      result == "MainQuery -> SubQuery"
   }

   def "should perform query and return paginated list result"() {
      given:
      def registration = new MultiEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new MultiEntityQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.all())

      then:
      result.size() == 6
      result*.name == ["Entity 1", "Entity 2", "Entity 3", "Entity 4", "Entity 5", "Entity 6"]
   }

   def "should perform query and return optional result"() {
      given:
      def registration = new OptionalEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new OptionalEntityQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.optional())

      then:
      result.isPresent()
      result.get().name == "Optional Entity"
   }

   def "should perform query and return paged result"() {
      given:
      def registration = new MultiEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new MultiEntityQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.paged(0, 1, 6))

      then:
      with(result) {
         content.size() == 1
         content[0].name == "Entity 1"
         content[0].flag
         totalElements == 6
         totalPages == 6
         page == 0
         size == 1
      }
   }

   def "should perform query and return sliced result"() {
      given:
      def registration = new MultiEntityQueryPerformer()
      def dispatcher = new DispatcherRegistry([], [registration])
      def query = new MultiEntityQuery()

      when:
      def result = dispatcher.perform(query, ResultStrategy.sliced(1, 1))

      then:
      with(result) {
         content.size() == 1
         content[0].name == "Entity 2"
         !content[0].flag
         offset == 1
         limit == 1
         hasNext
      }
   }

   class TestAutonomousCommand extends AutonomousCommand<String> {
      @Override
      protected String execute(AutonomousCommandContext context) {
         assert context != null
         return "Executed Autonomous Command"
      }
   }

   class TestAutonomousQuery extends AutonomousQuery<String> {
      @Override
      protected <PAGE> PAGE perform(AutonomousQueryContext context, ResultStrategy<String, PAGE> pagination) {
         assert context != null
         return pagination.expandSingle("Performed Autonomous Query")
      }
   }

   class ChainedAutonomousCommand extends AutonomousCommand<String> {
      @Override
      protected String execute(AutonomousCommandContext context) {
         def subResult = context.execute(new SubAutonomousCommand())
         def queryResult = context.perform(new SubAutonomousQuery(), ResultStrategy.single())
         return "Main -> ${subResult} -> ${queryResult}"
      }
   }

   class ChainedAutonomousQuery extends AutonomousQuery<String> {
      @Override
      protected <PAGE> PAGE perform(AutonomousQueryContext context, ResultStrategy<String, PAGE> pagination) {
         def result = context.perform(new SubAutonomousQuery(), pagination)
         return pagination.expandSingle("MainQuery -> ${result}")
      }
   }

   class SubAutonomousCommand extends AutonomousCommand<String> {
      @Override
      protected String execute(AutonomousCommandContext context) {
         return "SubCommand"
      }
   }

   class SubAutonomousQuery extends AutonomousQuery<String> {
      @Override
      protected <PAGE> PAGE perform(AutonomousQueryContext context, ResultStrategy<String, PAGE> pagination) {
         return pagination.expandSingle("SubQuery")
      }
   }

   class MultiEntityQuery extends Query<DummyEntity> {}

   class MultiEntityQueryPerformer implements QueryPerformer<MultiEntityQuery, DummyEntity> {
      @Override
      <PAGE> PAGE perform(MultiEntityQuery query, ResultStrategy<DummyEntity, PAGE> pagination) {
         def entities = [
               DummyEntity.of(1L, "Entity 1", true),
               DummyEntity.of(2L, "Entity 2", false),
               DummyEntity.of(3L, "Entity 3", true),
               DummyEntity.of(4L, "Entity 4", false),
               DummyEntity.of(5L, "Entity 5", true),
               DummyEntity.of(6L, "Entity 6", false),
         ]
         return pagination.expand(entities)
      }
   }

   class OptionalEntityQuery extends Query<DummyEntity> {}

   class OptionalEntityQueryPerformer implements QueryPerformer<OptionalEntityQuery, DummyEntity> {
      @Override
      <PAGE> PAGE perform(OptionalEntityQuery query, ResultStrategy<DummyEntity, PAGE> pagination) {
         return pagination.expandSingle(DummyEntity.of(1L, "Optional Entity", true))
      }
   }

   static class ReadNameCommand extends Command<String> {}

   static class ReadNameCommandExecutor implements DelegatingCommandExecutor<ReadNameCommand, String> {
      String execute(AutonomousCommandContext context, ReadNameCommand command) {
         return context.perform(new DummyEntityQuery(name: 'Test Entity 2'), ResultStrategy.single()).name
      }
   }

   def "a contextual command executor can issue a query through the same decorated dispatcher"() {
      given:
      def registration = new ReadNameCommandExecutor()
      def registered = explicit ? OperationRegistration.command(ReadNameCommand, registration) : registration
      def registry = new DispatcherRegistry([registered], [new DummyEntityQueryPerformer()])
      def calls = []
      def interceptor = { query, strategy, next ->
         calls << query.class
         next.invoke(strategy)
      } as QueryInterceptor
      def dispatcher = new DispatcherDecorator(registry, [], [interceptor])

      expect:
      dispatcher.execute(new ReadNameCommand()) == 'Test Entity 2'
      calls == [DummyEntityQuery]

      where:
      explicit << [false, true]
   }
}
