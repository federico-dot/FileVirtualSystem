package it.virtualfs.validation;

import it.virtualfs.error.FileSystemException;

import java.text.Normalizer;

public final class InputSanitizer {
    private InputSanitizer() {}

    public static String name(String input) {
        String name = checked(input, 80).strip();
        if (name.isBlank() || name.equals(".") || name.equals("..")
                || name.contains("/") || name.contains("\\")) {
            throw new FileSystemException("Usa un nome senza separatori di percorso.");
        }
        return name;
    }

    public static String query(String input) {
        String query = checked(input, 80).strip();
        if (query.isBlank()) {
            throw new FileSystemException("Inserisci il testo da cercare.");
        }
        return query;
    }

    public static String content(String input) {
        return checked(input, 2_000);
    }

    private static String checked(String input, int maxLength) {
        if (input.length() > maxLength * 2 || input.codePoints().anyMatch(InputSanitizer::forbidden)) {
            throw new FileSystemException("Testo troppo lungo o con caratteri di controllo.");
        }
        String text = Normalizer.normalize(input, Normalizer.Form.NFC);
        if (text.codePointCount(0, text.length()) > maxLength) {
            throw new FileSystemException("Testo troppo lungo.");
        }
        return text;
    }

    private static boolean forbidden(int codePoint) {
        int type = Character.getType(codePoint);
        return Character.isISOControl(codePoint) || type == Character.FORMAT
                || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                || type == Character.SURROGATE;
    }
}
