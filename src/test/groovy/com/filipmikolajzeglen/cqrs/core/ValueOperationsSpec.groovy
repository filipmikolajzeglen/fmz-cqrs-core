package com.filipmikolajzeglen.cqrs.core

import com.filipmikolajzeglen.values.Choice
import com.filipmikolajzeglen.values.Input
import spock.lang.Specification

class ValueOperationsSpec extends Specification {
   def dispatcher = new DispatcherRegistry([], [])

   def "the command resolves a default before dispatching the optional filter"() {
      expect:
      dispatcher.execute(new ValueOperations.ExportCommand(choice)) == expected

      where:
      choice                     | expected
      Choice.useDefault()        | [true]
      Choice.of(Input.omitted()) | [true, false]
      Choice.of(Input.of(true))  | [true]
      Choice.of(Input.of(false)) | [false]
   }

   def "a query argument and the cardinality of its result are independent"() {
      expect:
      dispatcher.perform(new ValueOperations.StatusQuery(Input.of(null)), ResultStrategy.optional()) == Optional.empty()
      dispatcher.perform(new ValueOperations.StatusQuery(Input.of(false)), ResultStrategy.optional()) == Optional.of(false)
   }
}
