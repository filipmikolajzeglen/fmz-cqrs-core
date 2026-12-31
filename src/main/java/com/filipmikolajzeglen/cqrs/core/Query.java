package com.filipmikolajzeglen.cqrs.core;

/**
 * Marker class for all queries in the CQRS pattern.
 * Used to indicate a query that can be performed by a {@link QueryPerformer}.
 *
 * @param <TYPE> the element type of the query result
 */
public abstract class Query<TYPE> implements Operation
{
}
