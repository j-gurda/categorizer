package com.zilch.categorizer.api.response;

import java.util.List;

/**
 * Spring-agnostic page wrapper returned for paginated endpoints.
 * <p>
 * Defined here (no Spring dependency) so API-module consumers can deserialize
 * paginated responses without pulling in Spring Data.
 */
public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {}
