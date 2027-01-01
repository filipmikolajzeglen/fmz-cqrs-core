package com.filipmikolajzeglen.cqrs.core;

import java.util.*;
import java.util.function.Supplier;

/** Exact internal rights. Unknown types are denied and identity is resolved on every dispatch. */
public final class AccessRules {
    public static AccessRules forUser(Supplier<AccessGrants> current) {
        return new AccessRules(current);
    }

    private sealed interface Rule {}
    private record Right(Class<? extends Operation> operation, Set<Class<? extends AccessGroup>> groups) implements Rule {}
    private record Alias(Class<? extends Operation> target) implements Rule {}

    private final Supplier<AccessGrants> current;
    private final Map<Class<? extends Operation>, Rule> entries = new HashMap<>();

    private AccessRules(Supplier<AccessGrants> current) {
        this.current = Objects.requireNonNull(current);
    }

    @SafeVarargs
    public final AccessRules operation(Class<? extends Operation> type, Class<? extends AccessGroup>... groups) {
        return add(type, new Right(type, Set.of(groups)));
    }

    public AccessRules sameAccessAs(Class<? extends Operation> type, Class<? extends Operation> target) {
        return add(type, new Alias(Objects.requireNonNull(target)));
    }

    private AccessRules add(Class<? extends Operation> type, Rule rule) {
        if (entries.putIfAbsent(Objects.requireNonNull(type), rule) != null)
            throw new IllegalArgumentException("Duplicate access rule for " + type.getName());
        return this;
    }

    public ExecutionPolicy build() {
        var catalog = Map.copyOf(entries);
        var user = current;
        // Only class metadata is cached. Each dispatch asks for the current grants again.
        var rights = new ClassValue<Optional<Right>>() {
            @Override protected Optional<Right> computeValue(Class<?> type) {
                return Optional.ofNullable(resolve(type.asSubclass(Operation.class), catalog));
            }
        };
        for (var type : catalog.keySet()) rights.get(type);
        return (context, operation) -> {
            var right = rights.get(operation.getClass())
                    .orElseThrow(() -> new SecurityException("No declared access rule"));
            var grants = user.get();
            if (grants == null || (!grants.operations().contains(right.operation()) && Collections.disjoint(grants.groups(), right.groups()))) throw new SecurityException("Access denied");
        };
    }

    private static Right resolve(Class<? extends Operation> type, Map<Class<? extends Operation>, Rule> catalog) {
        var rule = declaration(type, catalog);
        if (rule instanceof Alias alias) {
            var target = alias.target();
            boolean sameKind = (Command.class.isAssignableFrom(type) && Command.class.isAssignableFrom(target))
                    || (Query.class.isAssignableFrom(type) && Query.class.isAssignableFrom(target));
            if (!sameKind || !(declaration(target, catalog) instanceof Right right))
                throw new IllegalArgumentException("Expected a direct access rule of the same kind for " + type.getName());
            return right;
        }
        return rule instanceof Right right ? right : null;
    }

    private static Rule declaration(Class<? extends Operation> type, Map<Class<? extends Operation>, Rule> catalog) {
        var access = type.getDeclaredAnnotation(Access.class);
        var alias = type.getDeclaredAnnotation(SameAccessAs.class);
        var external = catalog.get(type);
        if ((access != null && alias != null) || (external != null && (access != null || alias != null)))
            throw new IllegalArgumentException("Conflicting access rules for " + type.getName());
        if (access != null) return new Right(type, Set.of(access.groups()));
        if (alias != null) return new Alias(alias.value());
        return external;
    }
}
