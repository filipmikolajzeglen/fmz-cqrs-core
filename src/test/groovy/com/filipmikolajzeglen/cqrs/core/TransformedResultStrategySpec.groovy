package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

import java.util.function.Function
import java.util.function.UnaryOperator

class TransformedResultStrategySpec extends Specification {

   def "a public query and an inner tuple reader transform only the requested window"() {
      given:
      def decoded = []
      def strategy = ResultStrategy.paged(1, 2).order('title', Order.Direction.ASC)
      def entities = strategy.transformed({ it.toUpperCase() } as Function,
            { rows -> rows.collect { it.toUpperCase() } } as Function, { 'label' } as UnaryOperator)
      def tuples = entities.transformed({ row -> decoded << row[0]; row[0] } as Function)

      when:
      def page = tuples.expand([['a'], ['b'], ['c'], ['d'], ['e']])

      then:
      decoded == ['c', 'd']
      page.content == ['C', 'D']
      page.totalElements == 5 && page.totalPages == 3
      tuples.orders*.property == ['label']
      strategy.orders*.property == ['title']

      when:
      decoded.clear()
      def fromDatabase = tuples.expandPage([['c'], ['d']], 5L)

      then:
      decoded == ['c', 'd']
      fromDatabase.content == page.content
      fromDatabase.page == 1 && fromDatabase.totalElements == 5 && fromDatabase.totalPages == 3
   }

   def "single item expansion and empty results preserve optionality"() {
      given:
      def strategy = ResultStrategy.optional().transformed({ n -> n + 1 } as Function)

      expect:
      strategy.expandSingle(2).get() == 3
      strategy.expandSingle(null).empty
      strategy.reduceEmpty().empty
   }

   def "do not transform scalar count or existence results"() {
      given:
      def strategy = original.transformed({ throw new AssertionError('unreachable') } as Function)

      expect:
      strategy.expandSingle(5) == one
      strategy.expandSingle(null) == zero
      strategy.expand([]) == zero

      where:
      original               | one  | zero
      ResultStrategy.count() | 1L   | 0L
      ResultStrategy.exist() | true | false
   }

   def "reject result assemblers that change the number of elements"() {
      given:
      def strategy = ResultStrategy.all().transformed(Function.identity(),
            { [] } as Function, UnaryOperator.identity())

      when:
      strategy.expand([1])

      then:
      thrown(IllegalStateException)
   }
}
