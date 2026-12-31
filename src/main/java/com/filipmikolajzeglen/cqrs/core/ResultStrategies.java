package com.filipmikolajzeglen.cqrs.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;

class SingleResultStrategy<TYPE> implements ResultStrategy<TYPE, TYPE>
{
   @Override
   public <S> TYPE expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      if (rows.size() > 1)
      {
         throw new IllegalStateException("Expected single result but found multiple");
      }
      return rows.isEmpty() ? reduceEmpty() : mapper.apply(rows.getFirst());
   }

   @Override
   public TYPE expand(List<TYPE> elements)
   {
      if (elements.isEmpty())
      {
         throw new NoSuchElementException("No result found");
      }
      if (elements.size() > 1)
      {
         throw new IllegalStateException("Expected single result but found multiple");
      }
      return elements.get(0);
   }

   @Override
   public TYPE expandSingle(TYPE element)
   {
      return element;
   }

   @Override
   public TYPE reduceEmpty()
   {
      throw new NoSuchElementException("No result found");
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.SINGLE;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, TYPE, R> visitor, TYPE page)
   {
      return visitor.visitSingle(this, page);
   }
}

class OptionalResultStrategy<TYPE> implements ResultStrategy<TYPE, Optional<TYPE>>
{
   @Override
   public <S> Optional<TYPE> expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      if (rows.size() > 1)
      {
         throw new IllegalStateException("Expected at most one result but found multiple");
      }
      return rows.isEmpty() ? reduceEmpty() : expandSingle(mapper.apply(rows.getFirst()));
   }

   @Override
   public Optional<TYPE> expand(List<TYPE> elements)
   {
      if (elements.isEmpty())
      {
         return Optional.empty();
      }
      if (elements.size() > 1)
      {
         throw new IllegalStateException("Expected at most one result but found multiple");
      }
      return Optional.of(elements.get(0));
   }

   @Override
   public Optional<TYPE> expandSingle(TYPE element)
   {
      return Optional.ofNullable(element);
   }

   @Override
   public Optional<TYPE> reduceEmpty()
   {
      return Optional.empty();
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.OPTIONAL;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, Optional<TYPE>, R> visitor, Optional<TYPE> page)
   {
      return visitor.visitOptional(this, page);
   }
}

class ExistResultStrategy<TYPE> implements ResultStrategy<TYPE, Boolean>
{
   @Override
   public <S> Boolean expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      return !rows.isEmpty();
   }

   @Override
   public Boolean expand(List<TYPE> elements)
   {
      return !elements.isEmpty();
   }

   @Override
   public Boolean expandSingle(TYPE element)
   {
      return element != null;
   }

   @Override
   public Boolean reduceEmpty()
   {
      return false;
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.EXIST;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, Boolean, R> visitor, Boolean page)
   {
      return visitor.visitExist(this, page);
   }
}

class CountResultStrategy<TYPE> implements ResultStrategy<TYPE, Long>
{
   @Override
   public <S> Long expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      return (long) rows.size();
   }

   @Override
   public Long expand(List<TYPE> elements)
   {
      return (long) elements.size();
   }

   @Override
   public Long expandSingle(TYPE element)
   {
      return element == null ? 0L : 1L;
   }

   @Override
   public Long reduceEmpty()
   {
      return 0L;
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.COUNT;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, Long, R> visitor, Long page)
   {
      return visitor.visitCount(this, page);
   }
}

class ListResultStrategy<TYPE> implements OrderedResultStrategy<TYPE, List<TYPE>>
{
   private final List<Order> sorts = new ArrayList<>();

   @Override
   public OrderedResultStrategy<TYPE, List<TYPE>> orderedByAsc(String property)
   {
      sorts.add(new Order(property, Order.Direction.ASC));
      return this;
   }

   @Override
   public OrderedResultStrategy<TYPE, List<TYPE>> orderedByDesc(String property)
   {
      sorts.add(new Order(property, Order.Direction.DESC));
      return this;
   }

   @Override
   public List<Order> getOrders()
   {
      return Collections.unmodifiableList(sorts);
   }

   @Override
   public List<TYPE> expand(List<TYPE> elements)
   {
      return elements;
   }

   @Override
   public List<TYPE> expandSingle(TYPE element)
   {
      return List.of(element);
   }

   @Override
   public List<TYPE> reduceEmpty()
   {
      return List.of();
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.LIST;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, List<TYPE>, R> visitor, List<TYPE> page)
   {
      return visitor.visitList(this, page);
   }
}

class FirstResultStrategy<TYPE> implements OrderedResultStrategy<TYPE, Optional<TYPE>>
{
   private final List<Order> sorts = new ArrayList<>();

   @Override
   public <S> Optional<TYPE> expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      return rows.isEmpty() ? reduceEmpty() : expandSingle(mapper.apply(rows.getFirst()));
   }

   @Override
   public OrderedResultStrategy<TYPE, Optional<TYPE>> orderedByAsc(String property)
   {
      sorts.add(new Order(property, Order.Direction.ASC));
      return this;
   }

   @Override
   public OrderedResultStrategy<TYPE, Optional<TYPE>> orderedByDesc(String property)
   {
      sorts.add(new Order(property, Order.Direction.DESC));
      return this;
   }

   @Override
   public List<Order> getOrders()
   {
      return Collections.unmodifiableList(sorts);
   }

   @Override
   public Optional<TYPE> expand(List<TYPE> elements)
   {
      return elements.isEmpty() ? Optional.empty() : Optional.ofNullable(elements.get(0));
   }

   @Override
   public Optional<TYPE> expandSingle(TYPE element)
   {
      return Optional.ofNullable(element);
   }

   @Override
   public Optional<TYPE> reduceEmpty()
   {
      return Optional.empty();
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.FIRST;
   }

   @Override
   public int getOffset()
   {
      return 0;
   }

   @Override
   public int getLimit()
   {
      return 1;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, Optional<TYPE>, R> visitor, Optional<TYPE> page)
   {
      return visitor.visitFirst(this, page);
   }
}

class PagedResultStrategy<TYPE> implements OrderedResultStrategy<TYPE, PagedResult<TYPE>>
{
   private final List<Order> sorts = new ArrayList<>();
   private final int page;
   private final int size;
   private final Integer totalCount;

   PagedResultStrategy(int page, int size)
   {
      this(page, size, null);
   }

   PagedResultStrategy(int page, int size, Integer totalCount)
   {
      if (page < 0 || size <= 0 || (totalCount != null && totalCount < 0) || (long) page * size > Integer.MAX_VALUE)
      {
         throw new IllegalArgumentException("Invalid page, page size or total count");
      }
      this.page = page;
      this.size = size;
      this.totalCount = totalCount;
   }

   @Override
   public <S> PagedResult<TYPE> expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      return window(rows, batch);
   }

   @Override
   public OrderedResultStrategy<TYPE, PagedResult<TYPE>> orderedByAsc(String property)
   {
      sorts.add(new Order(property, Order.Direction.ASC));
      return this;
   }

   @Override
   public OrderedResultStrategy<TYPE, PagedResult<TYPE>> orderedByDesc(String property)
   {
      sorts.add(new Order(property, Order.Direction.DESC));
      return this;
   }

   @Override
   public List<Order> getOrders()
   {
      return Collections.unmodifiableList(sorts);
   }

   @Override
   public PagedResult<TYPE> expand(List<TYPE> elements)
   {
      return window(elements, Function.identity());
   }

   private <S> PagedResult<TYPE> window(List<S> elements, Function<List<S>, List<TYPE>> map)
   {
      int fromIndex = Math.min(page * size, elements.size());
      int toIndex = (int) Math.min((long) fromIndex + size, elements.size());
      List<TYPE> content = map.apply(elements.subList(fromIndex, toIndex));
      int total = totalCount == null ? elements.size() : totalCount;
      int totalPages = Math.ceilDiv(total, size);

      return PagedResult.<TYPE>builder()
            .withContent(content)
            .withPage(page)
            .withSize(size)
            .withTotalElements(total)
            .withTotalPages(totalPages)
            .build();
   }

   @Override
   public PagedResult<TYPE> expandSingle(TYPE element)
   {
      if (page != 0)
      {
         throw new IllegalStateException("expandSingle can only be used with page = 0");
      }
      return expand(List.of(element));
   }

   @Override
   public PagedResult<TYPE> reduceEmpty()
   {
      return expand(List.of());
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.PAGED;
   }

   @Override
   public int getPage()
   {
      return page;
   }

   @Override
   public int getSize()
   {
      return size;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, PagedResult<TYPE>, R> visitor, PagedResult<TYPE> page)
   {
      return visitor.visitPaged(this, page);
   }
}

class SliceResultStrategy<TYPE> implements OrderedResultStrategy<TYPE, SliceResult<TYPE>>
{
   private final List<Order> sorts = new ArrayList<>();
   private final int offset;
   private final int limit;

   public SliceResultStrategy(int offset, int limit)
   {
      if (offset < 0 || limit <= 0 || limit == Integer.MAX_VALUE)
      {
         throw new IllegalArgumentException("Invalid slice offset or limit");
      }
      this.offset = offset;
      this.limit = limit;
   }

   @Override
   public <S> SliceResult<TYPE> expandMapped(List<S> rows, Function<S, TYPE> mapper,
         Function<List<S>, List<TYPE>> batch)
   {
      return window(rows, batch);
   }

   @Override
   public OrderedResultStrategy<TYPE, SliceResult<TYPE>> orderedByAsc(String property)
   {
      sorts.add(new Order(property, Order.Direction.ASC));
      return this;
   }

   @Override
   public OrderedResultStrategy<TYPE, SliceResult<TYPE>> orderedByDesc(String property)
   {
      sorts.add(new Order(property, Order.Direction.DESC));
      return this;
   }

   @Override
   public List<Order> getOrders()
   {
      return Collections.unmodifiableList(sorts);
   }

   @Override
   public SliceResult<TYPE> expand(List<TYPE> elements)
   {
      return window(elements, Function.identity());
   }

   private <S> SliceResult<TYPE> window(List<S> elements, Function<List<S>, List<TYPE>> map)
   {
      int fromIndex = Math.min(offset, elements.size());
      int toIndex = (int) Math.min((long) fromIndex + limit, elements.size());
      boolean hasNext = elements.size() > toIndex;
      List<TYPE> content = map.apply(elements.subList(fromIndex, toIndex));

      return SliceResult.<TYPE>builder()
            .withContent(content)
            .withOffset(offset)
            .withLimit(limit)
            .withHasNext(hasNext)
            .build();
   }

   @Override
   public SliceResult<TYPE> expandSingle(TYPE element)
   {
      if (offset != 0)
      {
         throw new IllegalStateException("expandSingle can only be used with offset = 0");
      }
      return expand(List.of(element));
   }

   @Override
   public SliceResult<TYPE> reduceEmpty()
   {
      return expand(List.of());
   }

   @Override
   public ResultStrategyType getType()
   {
      return ResultStrategyType.SLICED;
   }

   @Override
   public int getOffset()
   {
      return offset;
   }

   @Override
   public int getLimit()
   {
      return limit;
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<TYPE, SliceResult<TYPE>, R> visitor, SliceResult<TYPE> page)
   {
      return visitor.visitSliced(this, page);
   }
}

final class CursorResultStrategy<T> implements OrderedResultStrategy<T, CursorResult<T>>
{
   private final List<Order> orders = new ArrayList<>();
   private final int limit;
   private final String cursor;

   CursorResultStrategy(int limit, String cursor)
   {
      if (limit <= 0 || limit == Integer.MAX_VALUE)
      {
         throw new IllegalArgumentException("Cursor limit must leave room for one extra row");
      }
      this.limit = limit;
      this.cursor = cursor;
   }

   @Override public int getLimit() { return limit; }
   @Override public String getCursor() { return cursor; }
   @Override public ResultStrategyType getType() { return ResultStrategyType.CURSOR; }
   @Override public List<Order> getOrders() { return Collections.unmodifiableList(orders); }

   @Override
   public OrderedResultStrategy<T, CursorResult<T>> orderedByAsc(String property)
   {
      orders.add(new Order(property, Order.Direction.ASC));
      return this;
   }

   @Override
   public OrderedResultStrategy<T, CursorResult<T>> orderedByDesc(String property)
   {
      orders.add(new Order(property, Order.Direction.DESC));
      return this;
   }

   @Override
   public CursorResult<T> expandCursor(List<T> content, String previousCursor, String nextCursor)
   {
      return new CursorResult<>(content, limit, previousCursor, nextCursor);
   }

   @Override
   public CursorResult<T> expand(List<T> elements)
   {
      throw new UnsupportedOperationException("Cursor pagination requires a keyset-aware performer using expandCursor");
   }

   @Override
   public CursorResult<T> expandSingle(T element)
   {
      return expand(List.of(element));
   }

   @Override
   public CursorResult<T> reduceEmpty()
   {
      return expandCursor(List.of(), null);
   }

   @Override
   public <R> R accept(ResultStrategyVisitor<T, CursorResult<T>, R> visitor, CursorResult<T> result)
   {
      return visitor.visitCursor(this, result);
   }
}
