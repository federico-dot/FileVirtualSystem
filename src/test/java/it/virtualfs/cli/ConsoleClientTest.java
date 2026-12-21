package it.virtualfs.cli;

import it.virtualfs.error.ExceptionShield;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.model.File;
import it.virtualfs.repository.file.BinaryFileRepository;
import it.virtualfs.service.FileSystemService;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ConsoleClientTest {
    @TempDir
    Path temp;

    @Test
    void invalidCommandsDoNotInterruptTheSession() throws IOException {
        var output = new StringWriter();
        var writer = new PrintWriter(output);
        var factory = new NodeFactory();
        var repository = new BinaryFileRepository(temp.resolve("example.dat"), factory);
        var service = new FileSystemService(repository, factory);
        var shield = new ExceptionShield(writer, Logger.getAnonymousLogger());
        var input = new StringReader("x".repeat(4_201) + """

                cat 9999999999
                touch ../privato
                mkdir
                touch
                mkdir OOP
                cd 0
                touch Appunti Java.md
                write 0 Composite e Iterator
                find content ITERATOR
                stats
                cat 0
                exit
                """);
        new ConsoleClient(input, writer, shield, service).run();
        String transcript = output.toString();
        assertTrue(transcript.contains("Comando troppo lungo."));
        assertTrue(transcript.contains("Inserisci un indice numerico valido."));
        assertTrue(transcript.contains("Manca il nome. Esempio: mkdir prova."));
        assertTrue(transcript.contains("Manca il nome. Esempio: touch appunti.txt."));
        assertTrue(transcript.contains("Usa un nome senza separatori"));
        assertTrue(transcript.contains("/OOP/Appunti Java.md (indice 0 in /OOP)"));
        assertTrue(transcript.contains("File: 1"));
        assertTrue(transcript.contains("Composite e Iterator"));
        assertFalse(transcript.contains("NumberFormatException"));
    }

    @Test
    void promptShowsTheCurrentPathAndReturnsToRootAfterRemoval() throws IOException {
        var output = new StringWriter();
        var writer = new PrintWriter(output);
        var factory = new NodeFactory();
        var repository = new BinaryFileRepository(temp.resolve("navigation.dat"), factory);
        var service = new FileSystemService(repository, factory);
        var shield = new ExceptionShield(writer, Logger.getAnonymousLogger());
        var input = new StringReader("""
                touch radice.txt
                mkdir Altro
                mkdir OOP
                cd 2
                touch primo.txt
                touch secondo.txt
                write 1 Contenuto del secondo
                cat 1
                mkdir Progetto
                cd 2
                pwd
                cd ..
                cd 0
                cd /
                mkdir Temporanea
                cd 3
                undo
                tree
                exit
                """);
        new ConsoleClient(input, writer, shield, service).run();
        String transcript = output.toString();
        assertTrue(transcript.contains("vfs:/> "));
        assertTrue(transcript.contains("vfs:/OOP/Progetto> /OOP/Progetto"));
        assertTrue(transcript.contains("Per spostarti, usa l’indice di una directory."));
        assertTrue(transcript.contains("vfs:/OOP> Contenuto del secondo"));
        assertTrue(transcript.contains("[0] radice.txt"));
        assertTrue(transcript.contains("  [0] primo.txt"));
        assertTrue(transcript.contains("Sei tornato alla radice."));
        assertEquals("", service.read(1));
        assertTrue(transcript.endsWith("vfs:/> "));
    }

    @Test
    void exceptionShieldHidesDiagnosticDetailsFromOutputAndLogs() {
        var output = new StringWriter();
        var logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        List<String> messages = new ArrayList<>();
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                messages.add(record.getMessage());
                assertNull(record.getThrown());
            }

            @Override public void flush() {}
            @Override public void close() {}
        });
        var shield = new ExceptionShield(new PrintWriter(output), logger);
        assertFalse(shield.execute(() -> { throw new IOException("/secret/archive"); }, "Salvataggio fallito."));
        assertFalse(shield.execute(() -> { throw new IllegalStateException("Private detail"); }, "Errore I/O."));
        assertTrue(output.toString().contains("Salvataggio fallito."));
        assertTrue(output.toString().contains("errore interno"));
        assertEquals(2, messages.size());
        for (String visibleText : List.of(output.toString(), messages.toString())) {
            assertFalse(visibleText.contains("secret"));
            assertFalse(visibleText.contains("Private detail"));
        }
    }
}
