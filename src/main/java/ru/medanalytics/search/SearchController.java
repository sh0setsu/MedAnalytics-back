package ru.medanalytics.search;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class SearchController {
    private final SearchService search;

    @GetMapping
    public JsonNode search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "relevance") String sort,
            @RequestParam(defaultValue = "0") String page,
            @RequestParam(defaultValue = "10") String size
    ) {
        return search.search(new SearchService.Filters(
                q, type, author, from, to, sort, page, size
        ));
    }

    @GetMapping("/authors")
    public JsonNode authors() {
        return search.authors();
    }
}