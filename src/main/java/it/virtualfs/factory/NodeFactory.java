package it.virtualfs.factory;

import it.virtualfs.error.FileSystemException;
import it.virtualfs.model.Directory;
import it.virtualfs.model.File;
import it.virtualfs.model.FileSystemNode;
import it.virtualfs.validation.InputSanitizer;

import java.util.List;

public final class NodeFactory {
    public enum Kind { DIRECTORY, FILE }

    public FileSystemNode create(Kind kind, int id, String name) {
        return switch (kind) {
            case DIRECTORY -> directory(id, name, List.of());
            case FILE -> file(id, name, "");
        };
    }

    public Directory directory(int id, String name, List<FileSystemNode> children) {
        if (id < 0) {
            throw new FileSystemException("ID directory non valido.");
        }
        return new Directory(id, InputSanitizer.name(name), children);
    }

    public File file(int id, String name, String content) {
        if (id <= 0) {
            throw new FileSystemException("ID file non valido.");
        }
        return new File(id, InputSanitizer.name(name), InputSanitizer.content(content));
    }
}
