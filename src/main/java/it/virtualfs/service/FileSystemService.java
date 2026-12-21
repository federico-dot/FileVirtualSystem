package it.virtualfs.service;

import it.virtualfs.error.FileSystemException;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.model.Directory;
import it.virtualfs.model.File;
import it.virtualfs.model.FileSystemNode;
import it.virtualfs.model.FileSystemState;
import it.virtualfs.model.NodeTraversal;
import it.virtualfs.repository.Repository;
import it.virtualfs.search.SearchStrategy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.StreamSupport;

public final class FileSystemService {
    private final Repository<FileSystemState> repository;
    private final NodeFactory factory;
    private FileSystemState state;
    private FileSystemState previous;

    public FileSystemService(Repository<FileSystemState> repository, NodeFactory factory) throws IOException {
        this.repository = repository;
        this.factory = factory;
        state = repository.load().orElseGet(
                () -> new FileSystemState(factory.directory(0, "radice", List.of()), 1));
    }

    public Directory root() {
        return state.root();
    }

    public Directory directory(int id) {
        if (find(id).node() instanceof Directory directory) {
            return directory;
        }
        throw new FileSystemException("Per spostarti, usa l’indice di una directory.");
    }

    public Directory parentOf(int id) {
        if (id == 0) {
            return root();
        }
        for (var visit : new NodeTraversal(root())) {
            if (visit.node() instanceof Directory directory
                    && directory.children().stream().anyMatch(child -> child.id() == id)) {
                return directory;
            }
        }
        throw new FileSystemException("Elemento inesistente.");
    }

    public String directoryPath(int id) {
        List<String> names = new ArrayList<>();
        for (var visit : new NodeTraversal(root())) {
            int depth = visit.depth();
            while (names.size() > Math.max(0, depth - 1)) {
                names.remove(names.size() - 1);
            }
            if (depth > 0) {
                names.add(visit.node().name());
            }
            if (visit.node().id() == id) {
                if (visit.node() instanceof Directory) {
                    return "/" + String.join("/", names);
                }
                throw new FileSystemException("Per spostarti, usa l’indice di una directory.");
            }
        }
        throw new FileSystemException("Directory inesistente. Usa tree per vedere gli ID.");
    }

    public int add(NodeFactory.Kind kind, int parentId, String name) throws IOException {
        var parent = find(parentId);
        if (!(parent.node() instanceof Directory)) {
            throw new FileSystemException("L’elemento padre deve essere una directory.");
        }
        if (parent.depth() >= FileSystemState.MAX_DEPTH) {
            throw new FileSystemException("Profondità massima raggiunta.");
        }
        int id = state.nextId();
        if (id == Integer.MAX_VALUE) {
            throw new FileSystemException("ID disponibili esauriti.");
        }
        var child = factory.create(kind, id, name);
        if (parent.node().children().stream().anyMatch(node -> node.name().equals(child.name()))) {
            throw new FileSystemException("Esiste già un elemento con quel nome nella directory.");
        }
        change(parentId, node -> {
            List<FileSystemNode> children = new ArrayList<>(node.children());
            children.add(child);
            return new Directory(node.id(), node.name(), children);
        }, id + 1);
        return id;
    }

    public String read(int id) {
        return requireFile(id).content();
    }

    public void write(int id, String content) throws IOException {
        var file = requireFile(id);
        var updated = factory.file(id, file.name(), content);
        if (!updated.equals(file)) {
            change(id, node -> updated, state.nextId());
        }
    }

    public void remove(int id) throws IOException {
        find(id);
        if (id == 0) {
            throw new FileSystemException("La radice è permanente.");
        }
        var updated = removeFrom(root(), id);
        commit(new FileSystemState(updated, state.nextId()));
    }

    public void undo() throws IOException {
        if (previous == null) {
            throw new FileSystemException("Nessuna modifica da annullare.");
        }
        var restored = new FileSystemState(previous.root(), state.nextId());
        repository.save(restored);
        state = restored;
        previous = null;
    }

    public List<File> search(SearchStrategy strategy) {
        return StreamSupport.stream(new NodeTraversal(root()).spliterator(), false)
                .map(NodeTraversal.Visit::node)
                .filter(File.class::isInstance)
                .map(File.class::cast)
                .filter(strategy::matches)
                .toList();
    }

    private File requireFile(int id) {
        if (find(id).node() instanceof File file) {
            return file;
        }
        throw new FileSystemException("Seleziona l’ID di un file.");
    }

    private NodeTraversal.Visit find(int id) {
        for (var visit : new NodeTraversal(root())) {
            if (visit.node().id() == id) {
                return visit;
            }
        }
        throw new FileSystemException("ID inesistente. Usa tree per vedere gli ID.");
    }

    private void change(int id, UnaryOperator<FileSystemNode> edit, int nextId) throws IOException {
        var updated = (Directory) replace(root(), id, edit);
        commit(new FileSystemState(updated, nextId));
    }

    private void commit(FileSystemState updated) throws IOException {
        repository.save(updated);
        previous = state;
        state = updated;
    }

    private FileSystemNode replace(FileSystemNode node, int id, UnaryOperator<FileSystemNode> edit) {
        if (node.id() == id) {
            return edit.apply(node);
        }
        if (node instanceof Directory directory) {
            var children = directory.children().stream().map(child -> replace(child, id, edit)).toList();
            return withChildren(directory, children);
        }
        return node;
    }

    private Directory removeFrom(Directory directory, int id) {
        var children = directory.children().stream()
                .filter(child -> child.id() != id)
                .map(child -> child instanceof Directory nested ? removeFrom(nested, id) : child)
                .toList();
        return withChildren(directory, children);
    }

    private Directory withChildren(Directory directory, List<FileSystemNode> children) {
        if (children.equals(directory.children())) {
            return directory;
        }
        return new Directory(directory.id(), directory.name(), children);
    }
}
