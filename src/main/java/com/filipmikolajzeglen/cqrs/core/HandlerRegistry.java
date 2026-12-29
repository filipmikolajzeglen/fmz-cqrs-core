package com.filipmikolajzeglen.cqrs.core;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Resolve handlers by operation class, independently of registration order and previous lookups. */
class HandlerRegistry<KEY, TYPE>
{
   private final Map<Class<?>, TYPE> definitions;
   private final Map<Class<?>, TYPE> handlers = new ConcurrentHashMap<>();

   HandlerRegistry(List<TYPE> handlerList, Class<?> baseClass)
   {
      this(handlerList, baseClass, Object::getClass);
   }

   HandlerRegistry(List<TYPE> handlerList, Class<?> baseClass, Function<Object, Class<?>> targetClass)
   {
      Class<?> contract = baseClass == Command.class ? CommandHandler.class : QueryHandler.class;
      for (TYPE handler : handlerList)
      {
         Class<?> implementation = targetClass.apply(handler);
         Class<?> key = handler instanceof HandlerRegistration.Bound bound
               ? bound.type() : resolve(implementation, contract, Map.of());
         if (key == null || !baseClass.isAssignableFrom(key))
         {
            throw new IllegalArgumentException("Cannot determine handled type for handler " + implementation.getName()
                  + ". Use HandlerRegistration to supply an explicit key.");
         }
         if (AutonomousCommand.class.isAssignableFrom(key) || AutonomousQuery.class.isAssignableFrom(key))
         {
            throw new IllegalArgumentException("Autonomous operation already handles itself: " + key.getName());
         }
         TYPE previous = handlers.putIfAbsent(key, handler);
         if (previous != null)
         {
            throw new IllegalArgumentException("Duplicate handlers for " + key.getName() + ": "
                  + targetClass.apply(previous).getName() + " and " + implementation.getName());
         }
      }
      definitions = Map.copyOf(handlers);
   }

   Map<Class<?>, TYPE> getHandlers()
   {
      return Map.copyOf(handlers);
   }

   TYPE get(KEY instance)
   {
      return handlers.computeIfAbsent(instance.getClass(), this::findNearest);
   }

   private TYPE findNearest(Class<?> type)
   {
      // Both operation roots are classes, so the superclass chain gives a unique closest match.
      for (Class<?> parent = type.getSuperclass(); parent != null; parent = parent.getSuperclass())
      {
         TYPE handler = definitions.get(parent);
         if (handler != null)
         {
            return handler;
         }
      }
      return null;
   }

   private static Class<?> resolve(Type type, Class<?> contract, Map<TypeVariable<?>, Type> inherited)
   {
      if (type == null)
      {
         return null;
      }
      Class<?> raw;
      Map<TypeVariable<?>, Type> bindings = inherited;
      if (type instanceof ParameterizedType parameterized)
      {
         raw = (Class<?>) parameterized.getRawType();
         Type[] arguments = parameterized.getActualTypeArguments();
         bindings = new HashMap<>(inherited);
         TypeVariable<?>[] parameters = raw.getTypeParameters();
         for (int i = 0; i < parameters.length; i++)
         {
            Type value = arguments[i] instanceof TypeVariable<?> variable
                  ? inherited.getOrDefault(variable, variable) : arguments[i];
            bindings.put(parameters[i], value);
         }
         if (raw == contract)
         {
            Type key = bindings.get(parameters[0]);
            if (key instanceof ParameterizedType operation)
            {
               key = operation.getRawType();
            }
            return key instanceof Class<?> keyClass ? keyClass : null;
         }
      }
      else
      {
         raw = (Class<?>) type;
      }
      if (!contract.isAssignableFrom(raw))
      {
         return null;
      }
      for (Type parent : raw.getGenericInterfaces())
      {
         Class<?> key = resolve(parent, contract, bindings);
         if (key != null)
         {
            return key;
         }
      }
      return resolve(raw.getGenericSuperclass(), contract, bindings);
   }
}
