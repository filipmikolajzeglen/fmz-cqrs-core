package com.filipmikolajzeglen.cqrs.core;

import java.util.List;

import lombok.Getter;

/** A forward-only page. The next cursor is null on the last page. */
@Getter
public final class CursorResult<T>
{
   private final List<T> content;
   private final int limit;
   private final String nextCursor;

   public CursorResult(List<T> content, int limit, String nextCursor)
   {
      this.content = List.copyOf(content);
      if (limit <= 0 || content.size() > limit || (nextCursor != null && (content.isEmpty() || nextCursor.isBlank())))
      {
         throw new IllegalArgumentException("Invalid cursor window");
      }
      this.limit = limit;
      this.nextCursor = nextCursor;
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
