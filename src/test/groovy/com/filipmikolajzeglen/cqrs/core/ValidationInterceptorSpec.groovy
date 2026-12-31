package com.filipmikolajzeglen.cqrs.core

import com.filipmikolajzeglen.values.Choice
import com.filipmikolajzeglen.values.Input
import jakarta.validation.ConstraintViolationException
import jakarta.validation.Validation
import jakarta.validation.Validator
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator
import spock.lang.Specification

class ValidationInterceptorSpec extends Specification {
   def factory = Validation.byDefaultProvider().configure()
         .messageInterpolator(new ParameterMessageInterpolator()).buildValidatorFactory()
   def gate = new ValidationInterceptor(factory.validator)
   def dispatcher = new DispatcherDecorator(new DispatcherRegistry([], []), [gate], [gate])

   def cleanup() {
      factory.close()
   }

   def "validate nested operations and preserve omission, delegation and false"() {
      expect:
      dispatcher.execute(new ValueOperations.ExportCommand(Choice.useDefault())) == [true]
      dispatcher.execute(new ValueOperations.ExportCommand(Choice.of(Input.omitted()))) == [true, false]
      dispatcher.execute(new ValueOperations.ExportCommand(Choice.of(Input.of(false)))) == [false]
   }

   def "invalid #type.simpleName stops at the correct operation"() {
      when:
      dispatcher.execute(new ValueOperations.ExportCommand(choice))

      then:
      def error = thrown(ConstraintViolationException)
      error.constraintViolations.size() == 1
      error.constraintViolations.first().rootBeanClass == type
      error.constraintViolations.first().propertyPath.toString() == 'active'

      where:
      choice                    | type
      Choice.of(null)           | ValueOperations.ExportCommand
      Choice.of(Input.of(null)) | ValueOperations.StatusQuery
   }

   def "one validation per dispatch and no result strategy replacement"() {
      given:
      def validator = Mock(Validator)
      def interceptor = new ValidationInterceptor(validator)
      def command = new ValueOperations.ExportCommand(Choice.useDefault())
      def query = new ValueOperations.StatusQuery(Input.of(false))
      def strategy = ResultStrategy.optional()
      def nested = new DispatcherDecorator(new DispatcherRegistry([], []), [interceptor], [interceptor])

      when:
      def result = nested.execute(command)

      then:
      result == [true]
      1 * validator.validate(command, _) >> ([] as Set)
      1 * validator.validate(_ as ValueOperations.StatusQuery, _) >> ([] as Set)
      0 * validator._

      when:
      def response = interceptor.intercept(query, strategy, { it } as QueryInvocation)

      then:
      1 * validator.validate(query, _) >> ([] as Set)
      response.is(strategy)
   }
}
