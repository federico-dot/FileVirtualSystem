package it.virtualfs.service;

import it.virtualfs.error.FileSystemException;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.model.FileSystemState;
import it.virtualfs.model.NodeTraversal;
import it.virtualfs.repository.Repository;
import it.virtualfs.search.SearchStrategy;

import java.io.IOException;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static it.virtualfs.factory.NodeFactory.Kind.DIRECTORY;
import static it.virtualfs.factory.NodeFactory.Kind.FILE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FileSystemServiceTest {
    private Repository<FileSystemState> repository;
    private FileSystemService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() throws IOException {
        repository = mock(Repository.class);
        when(repository.load()).thenReturn(Optional.empty());
        service = new FileSystemService(repository, new NodeFactory());
    }

    @Test
    void nestedDirectoriesContributeToCompositeStatistics() throws IOException {
        int directory = service.add(DIRECTORY, 0, "OOP");
        int file = service.add(FILE, directory, "Appunti");
        service.add(FILE, 0, "Lista");
        service.write(file, "Java 📚");
        assertEquals(2, service.root().fileCount());
        assertEquals(6, service.root().characterCount());
        assertEquals("Java 📚", service.read(file));
    }

    @Test
    void iteratorVisitsPreorderAndCanBeRestarted() throws IOException {
        int directory = service.add(DIRECTORY, 0, "OOP");
        int first = service.add(FILE, directory, "Appunti");
        int second = service.add(FILE, 0, "Lista");
        var traversal = new NodeTraversal(service.root());
        var iterator = traversal.iterator();
        assertEquals(new NodeTraversal.Visit(service.root(), 0), iterator.next());
        assertEquals(directory, iterator.next().node().id());
        var nested = iterator.next();
        assertEquals(first, nested.node().id());
        assertEquals(2, nested.depth());
        assertEquals(second, iterator.next().node().id());
        assertFalse(iterator.hasNext());
        assertThrows(NoSuchElementException.class, iterator::next);
        assertEquals(0, traversal.iterator().next().node().id());
    }

    @Test
    void searchStrategiesMatchDifferentFields() throws IOException {
        int byName = service.add(FILE, 0, "Java.md");
        int byContent = service.add(FILE, 0, "OOP.md");
        service.write(byContent, "Studio Java");
        assertEquals(byName, service.search(SearchStrategy.byName("JAVA")).get(0).id());
        assertEquals(byContent, service.search(SearchStrategy.byContent("JAVA")).get(0).id());
    }

    @Test
    void undoRestoresAnEntireSubtreeAndKeepsIdsMonotonic() throws IOException {
        int directory = service.add(DIRECTORY, 0, "OOP");
        int file = service.add(FILE, directory, "Appunti");
        service.write(file, "Java");
        service.remove(directory);
        assertEquals(0, service.root().fileCount());
        service.undo();
        assertEquals("Java", service.read(file));
        assertThrows(FileSystemException.class, service::undo);
        int temporary = service.add(FILE, 0, "Temporaneo");
        service.undo();
        assertTrue(service.add(FILE, 0, "Nuovo") > temporary);
    }

    @Test
    void failedSavePreservesCurrentStateAndUndo() throws IOException {
        int file = service.add(FILE, 0, "Appunti");
        service.write(file, "Versione salvata");
        doThrow(new IOException("/private/diagnostic")).doNothing().when(repository).save(any());
        assertThrows(IOException.class, () -> service.write(file, "Bozza"));
        assertEquals("Versione salvata", service.read(file));
        service.undo();
        assertEquals("", service.read(file));
        verify(repository, times(4)).save(any());
    }

    @Test
    void invalidNamesAndParentsAreRejectedBeforeSaving() throws IOException {
        assertThrows(FileSystemException.class, () -> service.add(FILE, 0, "../test"));
        assertThrows(FileSystemException.class, () -> service.add(FILE, 0, "test\u001b"));
        assertThrows(FileSystemException.class, () -> service.add(FILE, 55, "test"));
        verify(repository, never()).save(any());
        int file = service.add(FILE, 0, "Cafe\u0301");
        assertThrows(FileSystemException.class, () -> service.add(FILE, 0, "Café"));
        assertThrows(FileSystemException.class, () -> service.add(FILE, file, "altro"));
        assertThrows(FileSystemException.class, () -> service.remove(0));
        verify(repository, times(1)).save(any());
    }

    @Test
    void directoryDepthIsBounded() throws IOException {
        int parent = 0;
        for (int depth = 1; depth <= FileSystemState.MAX_DEPTH; depth++) {
            parent = service.add(DIRECTORY, parent, "Livello " + depth);
        }
        int deepest = parent;
        assertThrows(FileSystemException.class, () -> service.add(FILE, deepest, "Troppo profondo"));
    }
}
