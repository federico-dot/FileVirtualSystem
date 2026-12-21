package it.virtualfs.repository.file;

import it.virtualfs.error.FileSystemException;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.model.Directory;
import it.virtualfs.model.File;
import it.virtualfs.model.FileSystemNode;
import it.virtualfs.model.FileSystemState;
import it.virtualfs.repository.Repository;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public final class BinaryFileRepository implements Repository<FileSystemState> {
    private static final int MAGIC = 0x56465331;
    private static final long MAX_BYTES = 13_000_000;
    private final Path path;
    private final NodeFactory factory;

    public BinaryFileRepository(Path path, NodeFactory factory) {
        this.path = path.toAbsolutePath().normalize();
        this.factory = factory;
    }

    @Override
    public Optional<FileSystemState> load() throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > MAX_BYTES) {
            throw new IOException("Invalid archive file");
        }
        try (var input = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)))) {
            if (input.readInt() != MAGIC) {
                throw new IOException("Unknown archive format");
            }
            int nextId = input.readInt();
            var root = readNode(input, 0, new HashSet<>());
            if (!(root instanceof Directory directory) || input.read() != -1) {
                throw new IOException("Invalid archive structure");
            }
            return Optional.of(new FileSystemState(directory, nextId));
        } catch (FileSystemException error) {
            throw new IOException("Invalid archived node", error);
        }
    }

    private FileSystemNode readNode(DataInputStream input, int depth, Set<Integer> ids) throws IOException {
        if (depth > FileSystemState.MAX_DEPTH || ids.size() >= FileSystemState.MAX_ENTRIES) {
            throw new IOException("Archive exceeds tree limits");
        }
        int type = input.readUnsignedByte();
        int id = input.readInt();
        if (!ids.add(id)) {
            throw new IOException("Duplicate node id");
        }
        String name = input.readUTF();
        return switch (type) {
            case 1 -> factory.file(id, name, input.readUTF());
            case 2 -> readDirectory(input, depth, ids, id, name);
            default -> throw new IOException("Unknown node type");
        };
    }

    private Directory readDirectory(DataInputStream input, int depth, Set<Integer> ids,
                                    int id, String name) throws IOException {
        int size = input.readInt();
        if (size < 0 || size > FileSystemState.MAX_ENTRIES - ids.size()) {
            throw new IOException("Invalid child count");
        }
        var children = new ArrayList<FileSystemNode>();
        var names = new HashSet<String>();
        for (int index = 0; index < size; index++) {
            var child = readNode(input, depth + 1, ids);
            if (!names.add(child.name())) {
                throw new IOException("Duplicate sibling name");
            }
            children.add(child);
        }
        return factory.directory(id, name, children);
    }

    @Override
    public void save(FileSystemState state) throws IOException {
        Path temporary = Files.createTempFile(path.getParent(), "vfs-", ".tmp");
        try {
            try (var output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                output.writeInt(MAGIC);
                output.writeInt(state.nextId());
                writeNode(output, state.root());
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    private void writeNode(DataOutputStream output, FileSystemNode node) throws IOException {
        output.writeByte(node instanceof File ? 1 : 2);
        output.writeInt(node.id());
        output.writeUTF(node.name());
        if (node instanceof File file) {
            output.writeUTF(file.content());
        } else {
            output.writeInt(node.children().size());
            for (var child : node.children()) {
                writeNode(output, child);
            }
        }
    }
}
