package it.virtualfs.model;

public record File(int id, String name, String content) implements FileSystemNode {
    @Override
    public int fileCount() {
        return 1;
    }

    @Override
    public long characterCount() {
        return content.codePointCount(0, content.length());
    }
}
