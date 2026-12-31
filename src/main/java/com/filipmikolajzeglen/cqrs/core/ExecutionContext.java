package com.filipmikolajzeglen.cqrs.core;

import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

/** Immutable execution metadata. Values are held by reference and must themselves be immutable. */
public final class ExecutionContext
{
   private record Attribute(ContextKey<?> key, Object value) {}

   private static final ExecutionContext EMPTY = new ExecutionContext(Map.of());
   private final Map<String, Attribute> attributes;

   private ExecutionContext(Map<String, Attribute> attributes)
   {
      this.attributes = Map.copyOf(attributes);
   }

   public static ExecutionContext empty()
   {
      return EMPTY;
   }

   /** Return a new snapshot, replacing any previous value of this key. */
   public <T> ExecutionContext with(ContextKey<T> key, T value)
   {
      attribute(key);
      var copy = new HashMap<>(attributes);
      copy.put(key.name(), new Attribute(key, key.type().cast(Objects.requireNonNull(value, "value"))));
      return new ExecutionContext(copy);
   }

   public <T> Optional<T> find(ContextKey<T> key)
   {
      var entry = attribute(key);
      return entry == null ? Optional.empty() : Optional.of(key.type().cast(entry.value()));
   }

   public <T> T require(ContextKey<T> key)
   {
      return find(key).orElseThrow(() -> new NoSuchElementException("Missing context attribute " + key.name()));
   }

   private Attribute attribute(ContextKey<?> key)
   {
      var entry = attributes.get(key.name());
      if (entry != null && !entry.key().equals(key))
      {
         throw new IllegalArgumentException("Conflicting type or afterCommit policy for " + key.name());
      }
      return entry;
   }

   ExecutionContext forAfterCommit()
   {
      if (attributes.isEmpty())
      {
         return EMPTY;
      }
      var allowed = new HashMap<String, Attribute>();
      attributes.forEach((name, entry) -> {
         if (entry.key().includeAfterCommit())
         {
            allowed.put(name, entry);
         }
      });
      return allowed.isEmpty() ? EMPTY : new ExecutionContext(allowed);
   }
}
