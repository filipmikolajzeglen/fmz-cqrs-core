package com.filipmikolajzeglen.cqrs.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.slf4j.MDC;

/** Immutable list of execution attributes owned by FMZ in SLF4J MDC during a scope. */
public final class MdcContext
{
   private record Binding(ContextKey<?> key, String name) {}

   private static final Set<Class<?>> TYPES = Set.of(String.class, UUID.class, Boolean.class, Integer.class, Long.class);
   private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9._-]{0,63}");
   private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}]");
   private static final int MAX_LENGTH = 256;
   private static final MdcContext EMPTY = new MdcContext(List.of());

   private final List<Binding> bindings;

   private MdcContext(List<Binding> bindings)
   {
      this.bindings = List.copyOf(bindings);
   }

   /** Use the context key names as MDC names. No keys means no access to MDC. */
   public static MdcContext of(ContextKey<?>... keys)
   {
      var result = EMPTY;
      for (var key : keys)
      {
         result = result.with(key, key.name());
      }
      return result;
   }

   /** Add a key under an explicit log field name. Each key and name can be used once. */
   public MdcContext with(ContextKey<?> key, String name)
   {
      Objects.requireNonNull(key, "key");
      if (name == null || !NAME.matcher(name).matches() || !TYPES.contains(key.type())
            || bindings.stream().anyMatch(b -> b.name().equals(name) || b.key().name().equals(key.name())))
      {
         throw new IllegalArgumentException("Invalid or duplicate MDC mapping for " + key.name());
      }
      var copy = new ArrayList<>(bindings);
      copy.add(new Binding(key, name));
      return new MdcContext(copy);
   }

   <R> R callWith(ExecutionContext context, Supplier<R> action)
   {
      if (bindings.isEmpty())
      {
         return action.get();
      }

      var previous = new String[bindings.size()];
      int installed = 0;
      try
      {
         for (var binding : bindings)
         {
            String value = context.find(binding.key()).map(MdcContext::render).orElse(null);
            previous[installed++] = MDC.get(binding.name());
            set(binding.name(), value);
         }
         return action.get();
      }
      finally
      {
         while (installed > 0)
         {
            installed--;
            set(bindings.get(installed).name(), previous[installed]);
         }
      }
   }

   private static void set(String name, String value)
   {
      if (Objects.equals(MDC.get(name), value))
      {
         return;
      }
      if (value == null)
      {
         MDC.remove(name);
      }
      else
      {
         MDC.put(name, value);
      }
   }

   private static String render(Object value)
   {
      String text = value.toString();
      if (text.length() > MAX_LENGTH)
      {
         text = text.substring(0, Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH);
      }
      return CONTROL.matcher(text).replaceAll(" ");
   }
}
