package com.filipmikolajzeglen.cqrs.core;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Resolve bindings by operation class, independently of registration order and previous lookups. */
class OperationRegistry<KEY, TYPE>
{
   private final Map<Class<?>, TYPE> definitions;
   private final Map<Class<?>, TYPE> bindings = new ConcurrentHashMap<>();

   OperationRegistry(List<TYPE> registrations, Class<?> baseClass)
   {
      this(registrations, baseClass, Object::getClass);
   }

   OperationRegistry(List<TYPE> registrations, Class<?> baseClass, Function<Object, Class<?>> targetClass)
   {
      Class<?> contract = baseClass == Command.class ? CommandExecutor.class : QueryPerformer.class;
      for (TYPE binding : registrations)
      {
         Class<?> implementation = targetClass.apply(binding);
         Class<?> key = binding instanceof OperationRegistration.Bound bound
               ? bound.type() : resolve(implementation, contract, Map.of());
         if (key == null || !baseClass.isAssignableFrom(key))
         {
            throw new IllegalArgumentException("Cannot determine operation type for " + implementation.getName()
                  + ". Use OperationRegistration to supply an explicit key.");
         }
         if (AutonomousCommand.class.isAssignableFrom(key) || AutonomousQuery.class.isAssignableFrom(key))
         {
            throw new IllegalArgumentException("Autonomous operation already handles itself: " + key.getName());
         }
         TYPE previous = bindings.putIfAbsent(key, binding);
         if (previous != null)
         {
            throw new IllegalArgumentException("Duplicate bindings for " + key.getName() + ": "
                  + targetClass.apply(previous).getName() + " and " + implementation.getName());
         }
      }
      definitions = Map.copyOf(bindings);
   }

   Map<Class<?>, TYPE> getRegistrations()
   {
      return Map.copyOf(bindings);
   }

   TYPE get(KEY instance)
   {
      return bindings.computeIfAbsent(instance.getClass(), this::findNearest);
   }

   private TYPE findNearest(Class<?> type)
   {
      // Both operation roots are classes, so the superclass chain gives a unique closest match.
      for (Class<?> parent = type.getSuperclass(); parent != null; parent = parent.getSuperclass())
      {
         TYPE binding = definitions.get(parent);
         if (binding != null)
         {
            return binding;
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
