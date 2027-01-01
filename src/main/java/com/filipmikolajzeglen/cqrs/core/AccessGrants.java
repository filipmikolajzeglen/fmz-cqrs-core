package com.filipmikolajzeglen.cqrs.core;

import java.util.*;

public record AccessGrants(Set<Class<? extends Operation>> operations, Set<Class<? extends AccessGroup>> groups) {
    public AccessGrants {
        operations = Set.copyOf(operations);
        groups = Set.copyOf(groups);
    }

    public static AccessGrants none() {
        return new AccessGrants(Set.of(), Set.of());
    }

    public AccessGrants allow(Class<? extends Operation> operation) {
        var next = new HashSet<>(operations);
        next.add(operation);
        return new AccessGrants(next, groups);
    }

    public AccessGrants allowGroup(Class<? extends AccessGroup> group) {
        var next = new HashSet<>(groups);
        next.add(group);
        return new AccessGrants(operations, next);
    }

    public static AccessGrants fromRoles(Class<?>... trustedRoles) {
        var operations = new HashSet<Class<? extends Operation>>();
        var groups = new HashSet<Class<? extends AccessGroup>>();
        for (var role : trustedRoles) {
            var grants = role.getDeclaredAnnotation(Grants.class);
            if (grants == null) throw new IllegalArgumentException("Unrecognized role " + role.getName());
            Collections.addAll(operations, grants.operations());
            Collections.addAll(groups, grants.groups());
        }
        return new AccessGrants(operations, groups);
    }

}
