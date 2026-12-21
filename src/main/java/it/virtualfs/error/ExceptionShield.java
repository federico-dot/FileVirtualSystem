package it.virtualfs.error;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.logging.Logger;

public final class ExceptionShield {
    @FunctionalInterface
    public interface Operation {
        void run() throws IOException;
    }

    private final PrintWriter output;
    private final Logger logger;

    public ExceptionShield(PrintWriter output, Logger logger) {
        this.output = output;
        this.logger = logger;
    }

    public boolean execute(Operation operation, String ioMessage) {
        try {
            operation.run();
            return true;
        } catch (FileSystemException error) {
            output.println(error.getMessage());
        } catch (IOException error) {
            logger.warning(() -> "Errore I/O (" + error.getClass().getSimpleName() + ")");
            output.println(ioMessage);
        } catch (RuntimeException error) {
            logger.severe(() -> "Errore applicativo (" + error.getClass().getSimpleName() + ")");
            output.println("Operazione interrotta per un errore interno.");
        }
        return false;
    }
}
