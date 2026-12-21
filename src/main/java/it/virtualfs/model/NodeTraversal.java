package it.virtualfs.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

public final class NodeTraversal implements Iterable<NodeTraversal.Visit> {
    public record Visit(FileSystemNode node, int depth) {}

    private final FileSystemNode root;

    public NodeTraversal(FileSystemNode root) {
        this.root = root;
    }

    @Override
    public Iterator<Visit> iterator() {
        return new DepthFirstIterator(root);
    }

    private static final class DepthFirstIterator implements Iterator<Visit> {
        private final Deque<Iterator<FileSystemNode>> levels = new ArrayDeque<>();

        DepthFirstIterator(FileSystemNode root) {
            levels.push(List.of(root).iterator());
        }

        @Override
        public boolean hasNext() {
            while (!levels.isEmpty() && !levels.peek().hasNext()) {
                levels.pop();
            }
            return !levels.isEmpty();
        }

        @Override
        public Visit next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            int depth = levels.size() - 1;
            var node = levels.peek().next();
            if (!node.children().isEmpty()) {
                levels.push(node.children().iterator());
            }
            return new Visit(node, depth);
        }
    }
}
