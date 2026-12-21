package it.virtualfs.model;

import it.virtualfs.error.FileSystemException;

import java.util.HashSet;
import java.util.Set;

public record FileSystemState(Directory root, int nextId) {
    public static final int MAX_ENTRIES = 1_000;
    public static final int MAX_DEPTH = 12;

    public FileSystemState {
        Set<Integer> ids = new HashSet<>();
        if (root.id() != 0 || nextId < 1) {
            throw new FileSystemException("Struttura dell’archivio non valida.");
        }
        for (var visit : new NodeTraversal(root)) {
            int id = visit.node().id();
            if (id < 0 || id >= nextId || !ids.add(id)
                    || ids.size() > MAX_ENTRIES || visit.depth() > MAX_DEPTH) {
                throw new FileSystemException("Struttura dell’archivio non valida o limite raggiunto.");
            }
        }
    }
}
