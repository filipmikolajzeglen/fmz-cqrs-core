package com.filipmikolajzeglen.cqrs.core

import spock.lang.Specification

class AccessRulesSpec extends Specification {
   interface Readers extends AccessGroup {}
   @Access(groups = Readers)
   static class ReadQuery extends Query<String> {}
   static class PrivateQuery extends ReadQuery {}
   static class WriteCommand extends Command<String> {}

   def "exact types, groups and revocation are checked on each call"() {
      given:
      def rights = AccessGrants.none().allowGroup(Readers)
      def policy = AccessRules.forUser({ rights }).operation(WriteCommand).build()

      when:
      policy.check(null, new ReadQuery())
      policy.check(null, new PrivateQuery())

      then:
      thrown(SecurityException)

      when:
      rights = AccessGrants.none().allow(WriteCommand)
      policy.check(null, new WriteCommand())
      policy.check(null, new ReadQuery())

      then:
      thrown(SecurityException)
   }

   def "conflicting declarations fail at startup"() {
      when:
      AccessRules.forUser({ null }).operation(ReadQuery).build()

      then:
      thrown(IllegalArgumentException)
   }
}
