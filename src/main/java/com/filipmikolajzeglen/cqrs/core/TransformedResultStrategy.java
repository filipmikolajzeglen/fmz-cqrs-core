package com.filipmikolajzeglen.cqrs.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Delegate reduction to the requested strategy and keep mapping inside the performer invocation. */
final class TransformedResultStrategy<S, T, R> implements OrderedResultStrategy<S, R>
{
   private final ResultStrategy<T, R> target;
   private final Function<? super S, ? extends T> assembler;
   private final Function<List<S>, List<T>> batch;
   private final List<Order> orders = new ArrayList<>();

   TransformedResultStrategy(ResultStrategy<T, R> target, Function<? super S, ? extends T> assembler,
         Function<List<S>, List<T>> batch, UnaryOperator<String> orderingMapper)
   {
      this.target = target;
      this.assembler = Objects.requireNonNull(assembler, "assembler");
      this.batch = Objects.requireNonNull(batch, "batch");
      Objects.requireNonNull(orderingMapper, "orderingMapper");
      if (target instanceof OrderedResultStrategy<?, ?> ordered)
      {
         for (Order order : ordered.getOrders())
         {
            order(orderingMapper.apply(order.getProperty()), order.getDirection());
         }
      }
   }

   @Override
   public <I> R expandMapped(List<I> rows, Function<I, S> previous, Function<List<I>, List<S>> previousBatch)
   {
      return target.expandMapped(rows, row -> map(previous.apply(row)), batchRows -> mapRows(previousBatch.apply(batchRows)));
   }

   private T map(S row)
   {
      return Objects.requireNonNull(assembler.apply(row), "assembler result");
   }

   private List<T> mapRows(List<S> rows)
   {
      if (rows.isEmpty())
      {
         return List.of();
      }
      int expected = rows.size();
      List<T> mapped = List.copyOf(batch.apply(rows));
      if (mapped.size() != expected)
      {
         throw new IllegalStateException("A result assembler must preserve row count");
      }
      return mapped;
   }

   @Override
   public R expand(List<S> rows)
   {
      return target.expandMapped(rows, this::map, this::mapRows);
   }

   @Override
   public R expandSingle(S row)
   {
      if (getType() == ResultStrategyType.COUNT || getType() == ResultStrategyType.EXIST)
      {
         return row == null ? target.reduceEmpty() : expand(List.of(row));
      }
      return target.expandSingle(row == null ? null : map(row));
   }

   @Override
   public R reduceEmpty()
   {
      return target.reduceEmpty();
   }

   @Override
   public R expandPage(List<S> content, long total)
   {
      return target.expandPage(mapRows(content), total);
   }

   @Override
   public R expandSlice(List<S> content, boolean hasNext)
   {
      return target.expandSlice(mapRows(content), hasNext);
   }

   @Override
   public R expandCursor(List<S> content, String nextCursor)
   {
      return target.expandCursor(mapRows(content), nextCursor);
   }

   @Override
   public R expandCursor(List<S> content, String previousCursor, String nextCursor)
   {
      return target.expandCursor(mapRows(content), previousCursor, nextCursor);
   }

   @Override public String getCursor() { return target.getCursor(); }
   @Override public ResultStrategyType getType() { return target.getType(); }
   @Override public int getPage() { return target.getPage(); }
   @Override public int getSize() { return target.getSize(); }
   @Override public int getOffset() { return target.getOffset(); }
   @Override public int getLimit() { return target.getLimit(); }

   @Override
   public List<Order> getOrders()
   {
      return List.copyOf(orders);
   }

   @Override
   public OrderedResultStrategy<S, R> orderedByAsc(String property)
   {
      return order(property, Order.Direction.ASC);
   }

   @Override
   public OrderedResultStrategy<S, R> orderedByDesc(String property)
   {
      return order(property, Order.Direction.DESC);
   }

   @Override
   public OrderedResultStrategy<S, R> order(String property, Order.Direction direction)
   {
      if (!(target instanceof OrderedResultStrategy<?, ?>))
      {
         throw new UnsupportedOperationException("Strategy does not support ordering");
      }
      orders.add(new Order(Objects.requireNonNull(property, "property"), Objects.requireNonNull(direction, "direction")));
      return this;
   }

   @Override
   public <V> V accept(ResultStrategyVisitor<S, R, V> visitor, R result)
   {
      return switch (getType())
      {
         case SINGLE -> visitor.visitSingle(this, result);
         case OPTIONAL -> visitor.visitOptional(this, result);
         case FIRST -> visitor.visitFirst(this, result);
         case LIST -> visitor.visitList(this, result);
         case PAGED -> visitor.visitPaged(this, result);
         case CURSOR -> visitor.visitCursor(this, result);
         case SLICED -> visitor.visitSliced(this, result);
         case EXIST -> visitor.visitExist(this, result);
         case COUNT -> visitor.visitCount(this, result);
      };
   }
}
