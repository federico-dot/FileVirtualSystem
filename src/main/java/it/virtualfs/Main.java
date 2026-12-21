package it.virtualfs;

import it.virtualfs.cli.ConsoleClient;
import it.virtualfs.error.ExceptionShield;
import it.virtualfs.error.FileSystemException;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.repository.file.BinaryFileRepository;
import it.virtualfs.service.FileSystemService;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.logging.Logger;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        var output = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        var shield = new ExceptionShield(output, Logger.getLogger("it.virtualfs"));
        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        boolean success = shield.execute(() -> {
            if (args.length != 0) {
                throw new FileSystemException("Avvia il programma senza argomenti.");
            }
            var factory = new NodeFactory();
            var repository = new BinaryFileRepository(Path.of("virtual-fs.dat"), factory);
            var service = new FileSystemService(repository, factory);
            new ConsoleClient(input, output, shield, service).run();
        }, "Impossibile leggere l’archivio o l’input. Controlla virtual-fs.dat e riprova.");
        if (!success) {
            System.exit(1);
        }
    }
}
