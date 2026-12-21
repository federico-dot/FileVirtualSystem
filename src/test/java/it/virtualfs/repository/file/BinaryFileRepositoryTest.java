package it.virtualfs.repository.file;

import it.virtualfs.factory.NodeFactory;
import it.virtualfs.service.FileSystemService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class BinaryFileRepositoryTest {
    @TempDir
    Path temp;

    @Test
    void roundTripPersistsUnicodeTreeAndIds() throws IOException {
        var path = temp.resolve("sample.dat");
        var factory = new NodeFactory();
        var repository = new BinaryFileRepository(path, factory);
        assertTrue(repository.load().isEmpty());
        var service = new FileSystemService(repository, factory);
        int directory = service.add(NodeFactory.Kind.DIRECTORY, 0, "Università");
        int file = service.add(NodeFactory.Kind.FILE, directory, "Ésame.md");
        service.write(file, "📚".repeat(2_000));
        var reloaded = new FileSystemService(new BinaryFileRepository(path, factory), factory);
        assertEquals(service.root(), reloaded.root());
        assertEquals("📚".repeat(2_000), reloaded.read(file));
        assertEquals(file + 1, reloaded.add(NodeFactory.Kind.FILE, 0, "Indice"));
        try (var paths = Files.list(temp)) {
            assertEquals(1, paths.count());
        }
    }

    @Test
    void corruptArchiveIsRejectedAndPreserved() throws IOException {
        var path = temp.resolve("sample.dat");
        byte[] corrupt = {86, 70, 83, 49, 0};
        Files.write(path, corrupt);
        var repository = new BinaryFileRepository(path, new NodeFactory());
        assertThrows(IOException.class, repository::load);
        assertArrayEquals(corrupt, Files.readAllBytes(path));
    }
}
