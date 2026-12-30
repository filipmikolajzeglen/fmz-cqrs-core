package com.filipmikolajzeglen.cqrs.core


import spock.lang.Specification

class QueryPerformerSpec extends Specification {

   def "should perform query and return expected result - #name"(String name, boolean flag) {
      given:
      def query = new DummyEntityQuery(name: name)
      def performer = new DummyEntityQueryPerformer()

      when:
      def result = performer.perform(query, ResultStrategy.single())

      then:
      result != null
      result.name == name
      result.flag == flag

      where:
      name     | flag
      'Test Entity 1' | true
      'Test Entity 4' | false
   }

   def "should throw NoSuchElementException"() {
      given:
      def query = new DummyEntityQuery(name: 'Test Entity 5')
      def performer = new DummyEntityQueryPerformer()

      when:
      performer.perform(query, ResultStrategy.single())

      then:
      thrown(NoSuchElementException)
   }

}
