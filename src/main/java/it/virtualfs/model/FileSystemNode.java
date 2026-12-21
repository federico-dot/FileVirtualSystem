package it.virtualfs.model;

import java.util.List;

public sealed interface FileSystemNode permits File, Directory {
    int id();
    String name();
    int fileCount();
    long characterCount();

    default List<FileSystemNode> children() {
        return List.of();
    }
}
