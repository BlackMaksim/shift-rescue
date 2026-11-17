package com.shiftrescue.domain;

import java.util.Set;

final class DomainInput {

    private DomainInput() {
    }

    static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must be nonblank.");
        }
    }

    static Set<String> copyIds(Set<String> ids, String field) {
        Set<String> copy = Set.copyOf(ids);
        for (String id : copy) {
            requireText(id, field);
        }
        return copy;
    }
}
