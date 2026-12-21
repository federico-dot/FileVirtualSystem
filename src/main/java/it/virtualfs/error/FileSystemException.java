package it.virtualfs.error;

public final class FileSystemException extends RuntimeException {
    public FileSystemException(String userMessage) {
        super(userMessage);
    }
}
