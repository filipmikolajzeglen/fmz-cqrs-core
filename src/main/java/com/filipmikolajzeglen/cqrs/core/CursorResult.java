package com.filipmikolajzeglen.cqrs.core;

import java.util.List;

import lombok.Getter;

/** A keyset window in display order. A missing neighbour has a null cursor. */
@Getter
public final class CursorResult<T>
{
   private final List<T> content;
   private final int limit;
   private final String previousCursor;
   private final String nextCursor;

   public CursorResult(List<T> content, int limit, String nextCursor)
   {
      this(content, limit, null, nextCursor);
   }

   public CursorResult(List<T> content, int limit, String previousCursor, String nextCursor)
   {
      this.content = List.copyOf(content);
      if (limit <= 0 || this.content.size() > limit
            || invalid(previousCursor) || invalid(nextCursor))
      {
         throw new IllegalArgumentException("Invalid cursor window");
      }
      this.limit = limit;
      this.previousCursor = previousCursor;
      this.nextCursor = nextCursor;
   }

   private boolean invalid(String token)
   {
      return token != null && (content.isEmpty() || token.isBlank());
   }

   public boolean hasPrevious()
   {
      return previousCursor != null;
   }

   public boolean isHasPrevious()
   {
      return hasPrevious();
   }

   public boolean hasNext()
   {
      return nextCursor != null;
   }

   /** Same bean property as SliceResult, also visible to JSON serializers. */
   public boolean isHasNext()
   {
      return hasNext();
   }
}
