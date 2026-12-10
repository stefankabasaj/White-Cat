package com.whitecat.os.common;

import jakarta.persistence.criteria.Predicate;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Shared JPA specifications for tenant-scoped queries. */
public final class Specs {

    private Specs() {
    }

    public static <T> Specification<T> organization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
    }

    /** An absent filter contributes no predicate. */
    public static <T> Specification<T> equal(String property, Object value) {
        if (value == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.equal(root.get(property), value);
    }

    public static <T> Specification<T> in(String property, java.util.Collection<?> values) {
        return (root, query, cb) -> root.get(property).in(values);
    }

    /** Case-insensitive "contains" across several string properties; LIKE wildcards are escaped. */
    public static <T> Specification<T> containsAny(String searchTerm, String... properties) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return Specification.unrestricted();
        }
        String pattern = "%" + escapeLike(searchTerm.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> {
            Predicate[] predicates = Arrays.stream(properties)
                    .map(property -> cb.like(cb.lower(root.<String>get(property)), pattern, '\\'))
                    .toArray(Predicate[]::new);
            return cb.or(predicates);
        };
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
