package it.virtualfs.search;

import it.virtualfs.model.File;
import it.virtualfs.validation.InputSanitizer;

import java.util.Locale;

@FunctionalInterface
public interface SearchStrategy {
    boolean matches(File file);

    static SearchStrategy byName(String query) {
        String normalized = InputSanitizer.query(query).toLowerCase(Locale.ROOT);
        return file -> file.name().toLowerCase(Locale.ROOT).contains(normalized);
    }

    static SearchStrategy byContent(String query) {
        String normalized = InputSanitizer.query(query).toLowerCase(Locale.ROOT);
        return file -> file.content().toLowerCase(Locale.ROOT).contains(normalized);
    }
}
