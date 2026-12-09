package com.whitecat.os.common;

import jakarta.persistence.criteria.Predicate;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Reusable JPA Specifications. Every tenant query starts from {@link #organization(UUID)}. */
public final class Specs {

    private Specs() {
    }

    public static <T> Specification<T> organization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
    }

    /** Returns null (ignored by Specification composition) when value is null. */
    public static <T> Specification<T> equal(String property, Object value) {
        if (value == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get(property), value);
    }

    public static <T> Specification<T> in(String property, java.util.Collection<?> values) {
        return (root, query, cb) -> root.get(property).in(values);
    }

    /** Case-insensitive "contains" across several string properties; LIKE wildcards are escaped. */
    public static <T> Specification<T> containsAny(String q, String... properties) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String pattern = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> {
            Predicate[] predicates = Arrays.stream(properties)
                    .map(p -> cb.like(cb.lower(root.<String>get(p)), pattern, '\\'))
                    .toArray(Predicate[]::new);
            return cb.or(predicates);
        };
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
