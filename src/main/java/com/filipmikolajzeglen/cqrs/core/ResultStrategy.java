package com.filipmikolajzeglen.cqrs.core;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Interface for handling various result strategies and result types.
 * <p>
 * Standard implementations:
 * <ul>
 *   <li>{@code single()} – Single result (throws if not exactly one result).</li>
 *   <li>{@code optional()} – Optional result (throws if more than one result).</li>
 *   <li>{@code all()} – List of results with optional sorting (see {@link OrderedResultStrategy}).</li>
 *   <li>{@code exist()} – Existence check (returns boolean).</li>
 *   <li>{@code count()} – Count of results (returns long).</li>
 *   <li>{@code first()} – First result as Optional with optional sorting (see {@link OrderedResultStrategy}).</li>
 *   <li>{@code paged(int page, int size, int totalCount)} – Page-based result with optional sorting (see {@link OrderedResultStrategy}).</li>
 *   <li>{@code cursor(int limit)} – Bidirectional keyset pagination with optional sorting.</li>
 *   <li>{@code sliced(int offset, int limit)} – Slice-based result with optional sorting (see {@link OrderedResultStrategy}).</li>
 * </ul>
 * <p>
 * Implementations supporting sorting implement {@link OrderedResultStrategy}.
 * </p>
 *
 * @param <DATA> the type of elements being processed
 * @param <RESULT> the type of the result
 */
public interface ResultStrategy<DATA, RESULT>
{
   /** Adapt the input row type without changing ordering, cardinality or pagination. */
   default <S> ResultStrategy<S, RESULT> transformed(Function<? super S, ? extends DATA> assembler)
   {
      return transformed(assembler, rows -> rows.stream().<DATA>map(assembler).toList(), UnaryOperator.identity());
   }

   /** Bind element and batch assemblers and translate requested sort keys for the internal query. */
   default <S> ResultStrategy<S, RESULT> transformed(Function<? super S, ? extends DATA> assembler,
         Function<List<S>, List<DATA>> batch, UnaryOperator<String> orderingMapper)
   {
      return new TransformedResultStrategy<>(this, assembler, batch, orderingMapper);
   }

   /** Apply row mapping during in-memory reduction. Window strategies restrict rows before mapping. */
   default <S> RESULT expandMapped(List<S> rows, Function<S, DATA> mapper, Function<List<S>, List<DATA>> batch)
   {
      return expand(batch.apply(rows));
   }

   /** Complete a page already restricted by the data source. Do not apply its offset again. */
   @SuppressWarnings("unchecked")
   default RESULT expandPage(List<DATA> content, long total)
   {
      int size = getSize();
      return (RESULT) new PagedResult<>(content, getPage(), size, total, Math.toIntExact(Math.ceilDiv(total, size)));
   }

   /** Complete a window when the data source provides only a next cursor. */
   default RESULT expandCursor(List<DATA> content, String nextCursor)
   {
      return expandCursor(content, null, nextCursor);
   }

   /** Complete a window in display order. Both tokens pass through assemblers unchanged. */
   default RESULT expandCursor(List<DATA> content, String previousCursor, String nextCursor)
   {
      throw new UnsupportedOperationException();
   }

   /** The exclusive starting position, or null on the first window. */
   default String getCursor()
   {
      throw new UnsupportedOperationException();
   }

   /** Complete a slice after removing any look-ahead row. */
   @SuppressWarnings("unchecked")
   default RESULT expandSlice(List<DATA> content, boolean hasNext)
   {
      return (RESULT) new SliceResult<>(content, getOffset(), getLimit(), hasNext);
   }

   /**
    * Expands a list of elements into the result according to the strategy.
    *
    * @param elements the list of elements to expand
    * @return the result
    */
   RESULT expand(List<DATA> elements);

   /**
    * Expands a single element into the result according to the strategy.
    *
    * @param element the element to expand
    * @return the result
    */
   RESULT expandSingle(DATA element);

   /**
    * Returns an empty result according to the strategy.
    *
    * @return the empty result
    */
   RESULT reduceEmpty();

   /**
    * Returns the type of result strategy.
    *
    * @return the result strategy type
    */
   ResultStrategyType getType();

   /**
    * Returns the current page number (if supported by the strategy).
    *
    * @return the page number
    * @throws UnsupportedOperationException if not supported by this strategy
    */
   default int getPage()
   {
      throw new UnsupportedOperationException();
   }

   /**
    * Returns the page size (if supported by the strategy).
    *
    * @return the page size
    * @throws UnsupportedOperationException if not supported by this strategy
    */
   default int getSize()
   {
      throw new UnsupportedOperationException();
   }

   /**
    * Returns the offset (if supported by the strategy).
    *
    * @return the offset
    * @throws UnsupportedOperationException if not supported by this strategy
    */
   default int getOffset()
   {
      throw new UnsupportedOperationException();
   }

   /**
    * Returns the limit (if supported by the strategy).
    *
    * @return the limit
    * @throws UnsupportedOperationException if not supported by this strategy
    */
   default int getLimit()
   {
      throw new UnsupportedOperationException();
   }

   /**
    * Accepts a visitor for this result strategy.
    *
    * @param visitor the visitor to accept
    * @param result    the result to visit
    * @param <R>     the return type of the visitor
    * @return the result from the visitor
    */
   <R> R accept(ResultStrategyVisitor<DATA, RESULT, R> visitor, RESULT result);

   /**
    * Returns a result strategy instance for a single element.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> ResultStrategy<TYPE, TYPE> single()
   {
      return new SingleResultStrategy<>();
   }

   /**
    * Returns a result strategy instance for an optional element.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> ResultStrategy<TYPE, Optional<TYPE>> optional()
   {
      return new OptionalResultStrategy<>();
   }

   /**
    * Returns a result strategy instance for all elements as a list.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> OrderedResultStrategy<TYPE, List<TYPE>> all()
   {
      return new ListResultStrategy<>();
   }

   /**
    * Returns a result strategy instance for checking existence.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> ResultStrategy<TYPE, Boolean> exist()
   {
      return new ExistResultStrategy<>();
   }

   /**
    * Returns a result strategy instance for counting elements.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> ResultStrategy<TYPE, Long> count()
   {
      return new CountResultStrategy<>();
   }

   /**
    * Returns a result strategy instance for the first element as optional.
    *
    * @param <TYPE> the element type
    * @return the result strategy instance
    */
   static <TYPE> OrderedResultStrategy<TYPE, Optional<TYPE>> first()
   {
      return new FirstResultStrategy<>();
   }

   /** Page a complete in-memory list or request a page and its count from a database performer. */
   static <TYPE> OrderedResultStrategy<TYPE, PagedResult<TYPE>> paged(int page, int size)
   {
      return new PagedResultStrategy<>(page, size);
   }

   /**
    * Returns a result strategy instance for paged results.
    *
    * @param <TYPE>     the element type
    * @param page       the page number
    * @param size       the page size
    * @param totalCount the total number of elements
    * @return the result strategy instance
    */
   static <TYPE> OrderedResultStrategy<TYPE, PagedResult<TYPE>> paged(int page, int size, int totalCount)
   {
      return new PagedResultStrategy<>(page, size, totalCount);
   }

   /**
    * Returns a result strategy instance for sliced results.
    *
    * @param <TYPE> the element type
    * @param offset the offset
    * @param limit  the limit
    * @return the result strategy instance
    */
   static <TYPE> OrderedResultStrategy<TYPE, SliceResult<TYPE>> sliced(int offset, int limit)
   {
      return new SliceResultStrategy<>(offset, limit);
   }

   /** Start keyset pagination without an offset or total count. */
   static <TYPE> OrderedResultStrategy<TYPE, CursorResult<TYPE>> cursor(int limit)
   {
      return new CursorResultStrategy<>(limit, null);
   }

   /** Use a previous or next cursor from the same query and ordering. */
   static <TYPE> OrderedResultStrategy<TYPE, CursorResult<TYPE>> cursor(int limit, String token)
   {
      if (token == null || token.isBlank())
      {
         throw new IllegalArgumentException("Expected a continuation cursor");
      }
      return new CursorResultStrategy<>(limit, token);
   }
}
