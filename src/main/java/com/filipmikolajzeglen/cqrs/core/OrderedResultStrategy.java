package com.filipmikolajzeglen.cqrs.core;

import java.util.List;

public interface OrderedResultStrategy<DATA, RESULT> extends ResultStrategy<DATA, RESULT>
{
   default OrderedResultStrategy<DATA, RESULT> order(String property, Order.Direction direction)
   {
      return orderedBy(property, direction);
   }

   /** Append a client sort key to the strategy in order of precedence. */
   default OrderedResultStrategy<DATA, RESULT> orderedBy(String property, Order.Direction direction)
   {
      return switch (direction)
      {
         case ASC -> orderedByAsc(property);
         case DESC -> orderedByDesc(property);
      };
   }

   OrderedResultStrategy<DATA, RESULT> orderedByAsc(String property);

   OrderedResultStrategy<DATA, RESULT> orderedByDesc(String property);

   List<Order> getOrders();
}
