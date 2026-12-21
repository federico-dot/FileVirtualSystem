package it.virtualfs.model;

import java.util.List;

public record Directory(int id, String name, List<FileSystemNode> children) implements FileSystemNode {
    public Directory {
        children = List.copyOf(children);
    }

    @Override
    public int fileCount() {
        return children.stream().mapToInt(FileSystemNode::fileCount).sum();
    }

    @Override
    public long characterCount() {
        return children.stream().mapToLong(FileSystemNode::characterCount).sum();
    }
}
