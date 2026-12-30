package com.filipmikolajzeglen.cqrs.core;

/**
 * Performs a specific type of query with a result strategy.
 *
 * @param <QUERY> the query type
 * @param <TYPE> the element type
 */
public interface QueryPerformer<QUERY extends Query<? extends TYPE>, TYPE>
{
   /**
    * Performs the given query with the specified result strategy.
    *
    * @param query the query to perform
    * @param resultStrategy the result strategy
    * @param <RESULT> the result type
    * @return the result
    */
   <RESULT> RESULT perform(QUERY query, ResultStrategy<TYPE, RESULT> resultStrategy);
}
