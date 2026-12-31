package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class CursorResultStrategySpec extends Specification {
   def "a cursor has no offset or total count and keeps its continuation across mapping"() {
      given:
      def strategy = ResultStrategy.cursor(2, 'start').orderedByDesc('title')
      def batches = []
      def inner = strategy.transformed({ throw new AssertionError() }, { rows ->
         batches << rows
         rows.collect { it.toString() }
      }, { 'name' })
      def visitor = Mock(ResultStrategyVisitor)

      def result = inner.expandCursor([5, 6], 'next')

      when:
      inner.accept(visitor, result)

      then:
      1 * visitor.visitCursor(inner, result)
      inner.cursor == 'start'
      inner.limit == 2
      inner.type == ResultStrategyType.CURSOR
      inner.orders*.property == ['name']
      inner.orders*.direction == [Order.Direction.DESC]
      batches == [[5, 6]]
      result.content == ['5','6']
      result.hasNext() && result.hasNext && result.nextCursor == 'next'
      result.limit == 2
      !inner.reduceEmpty().hasNext

      when:
      result.content.clear()

      then:
      thrown(UnsupportedOperationException)
   }

   def "first window and terminal window have distinct semantics"() {
      given:
      def first = ResultStrategy.cursor(2)

      expect:
      first.cursor == null
      first.reduceEmpty().content.empty
      !first.expandCursor([1,2], null).hasNext

      when:
      first.expand([1, 2, 3])

      then:
      thrown(UnsupportedOperationException)
   }

   def "reject invalid limit or continuation"() {
      when:
      ResultStrategy.cursor(limit, after)

      then:
      thrown(IllegalArgumentException)

      where:
      limit             | after
      -1                | 'x'
      0                 | 'x'
      Integer.MAX_VALUE | 'x'
      4                 | ''
      4                 | null
      4                 | '   '
   }

   def "assemblers keep both directions without reversing the mapped rows"() {
      given:
      def strategy = ResultStrategy.cursor(2,'position').transformed({ n -> 'v' + n })
      def result = strategy.expandCursor([3,4], 'before', 'after')

      expect:
      result.content == ['v3','v4']
      result.hasPrevious() && result.hasPrevious && result.previousCursor == 'before'
      result.hasNext() && result.hasNext && result.nextCursor == 'after'
      !strategy.reduceEmpty().hasPrevious()
      !strategy.expandCursor([1], 'after').hasPrevious()
   }

   def "reject invalid previous cursors"() {
      when:
      ResultStrategy.cursor(2).expandCursor(content, token, null)

      then:
      thrown(IllegalArgumentException)

      where:
      content | token
      []      | 'before'
      [1]     | '  '
   }
}
