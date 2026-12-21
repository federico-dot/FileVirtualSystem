package it.virtualfs.cli;

import it.virtualfs.error.ExceptionShield;
import it.virtualfs.error.FileSystemException;
import it.virtualfs.factory.NodeFactory;
import it.virtualfs.model.Directory;
import it.virtualfs.model.FileSystemNode;
import it.virtualfs.model.NodeTraversal;
import it.virtualfs.search.SearchStrategy;
import it.virtualfs.service.FileSystemService;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.util.Locale;

public final class ConsoleClient {
    private static final int MAX_LINE = 4_200;
    private final Reader input;
    private final PrintWriter output;
    private final ExceptionShield shield;
    private final FileSystemService service;
    private int currentDirectory;
    private String currentPath = "/";

    public ConsoleClient(Reader input, PrintWriter output, ExceptionShield shield, FileSystemService service) {
        this.input = input;
        this.output = output;
        this.shield = shield;
        this.service = service;
    }

    public void run() throws IOException {
        output.println("Virtual File System");
        output.println("Digita help per i comandi o exit per uscire.");
        output.println();
        while (true) {
            output.print("HOME:" + currentPath + "> ");
            output.flush();
            String line;
            try {
                line = readLine();
            } catch (FileSystemException error) {
                shield.execute(() -> {
                    throw error;
                }, "Errore di lettura.");
                continue;
            }
            if (line == null || line.strip().equalsIgnoreCase("exit")) {
                return;
            }
            shield.execute(() -> dispatch(line), "Salvataggio non riuscito. Riprova dopo aver verificato l’archivio.");
        }
    }

    private String readLine() throws IOException {
        var line = new StringBuilder();
        boolean tooLong = false;
        int next;
        while ((next = input.read()) != -1 && next != '\n') {
            if (line.length() < MAX_LINE) {
                line.append((char) next);
            } else {
                tooLong = true;
            }
        }
        if (tooLong) {
            throw new FileSystemException("Comando troppo lungo.");
        }
        if (next == -1 && line.isEmpty()) {
            return null;
        }
        if (!line.isEmpty() && line.charAt(line.length() - 1) == '\r') {
            line.setLength(line.length() - 1);
        }
        return line.toString();
    }

    private void dispatch(String line) throws IOException {
        String[] parts = line.stripLeading().split(" +", 3);
        String command = parts[0].toLowerCase(Locale.ROOT);
        if (!command.equals("write")) {
            parts = line.strip().split(" +", 3);
        }
        switch (command) {
            case "" -> {
            }
            case "help" -> {
                require(parts, 1, "help");
                help();
            }
            case "mkdir" -> add(parts, NodeFactory.Kind.DIRECTORY);
            case "touch" -> add(parts, NodeFactory.Kind.FILE);
            case "write" -> {
                require(parts, 3, "write INDICE TESTO");
                service.write(localNode(parts[1]).id(), parts[2]);
                output.println("File salvato.");
            }
            case "clear" -> {
                require(parts, 2, "clear INDICE");
                service.write(localNode(parts[1]).id(), "");
                output.println("File svuotato.");
            }
            case "cat" -> {
                require(parts, 2, "cat INDICE");
                output.println(service.read(localNode(parts[1]).id()));
            }
            case "rm" -> {
                require(parts, 2, "rm INDICE");
                service.remove(localNode(parts[1]).id());
                refreshPath();
                output.println("Elemento rimosso.");
            }
            case "undo" -> {
                require(parts, 1, "undo");
                service.undo();
                refreshPath();
                output.println("Ultima modifica annullata.");
            }
            case "cd" -> {
                require(parts, 2, "cd INDICE|..|/");
                int directory = switch (parts[1]) {
                    case "/" -> 0;
                    case ".." -> service.parentOf(currentDirectory).id();
                    default -> localNode(parts[1]).id();
                };
                currentPath = service.directoryPath(directory);
                currentDirectory = directory;
            }
            case "pwd" -> {
                require(parts, 1, "pwd");
                output.println(currentPath);
            }
            case "ls" -> {
                require(parts, 1, "ls");
                printCurrentDirectory();
            }
            case "tree" -> {
                require(parts, 1, "tree");
                printTree();
            }
            case "stats" -> {
                require(parts, 1, "stats");
                output.printf("File: %d | Caratteri: %d%n",
                        service.root().fileCount(), service.root().characterCount());
            }
            case "find" -> search(parts);
            default -> throw new FileSystemException("Comando sconosciuto. Digita help.");
        }
    }

    private void add(String[] parts, NodeFactory.Kind kind) throws IOException {
        String command = kind == NodeFactory.Kind.DIRECTORY ? "mkdir" : "touch";
        if (parts.length < 2) {
            throw new FileSystemException("Manca il nome. Esempio: " + command
                    + (kind == NodeFactory.Kind.DIRECTORY ? " prova." : " appunti.txt."));
        }
        String name = parts.length == 2 ? parts[1] : parts[1] + " " + parts[2];
        service.add(kind, currentDirectory, name);
        int index = service.directory(currentDirectory).children().size() - 1;
        output.println("Elemento creato con indice " + index + " in " + currentPath + ".");
    }

    private FileSystemNode localNode(String token) {
        int index = index(token);
        var children = service.directory(currentDirectory).children();
        if (index >= children.size()) {
            throw new FileSystemException("Indice " + index + " inesistente in " + currentPath
                    + ". Usa ls per vedere gli elementi della cartella corrente.");
        }
        return children.get(index);
    }

    private void search(String[] parts) {
        require(parts, 3, "find name|content TESTO");
        SearchStrategy strategy = switch (parts[1]) {
            case "name" -> SearchStrategy.byName(parts[2]);
            case "content" -> SearchStrategy.byContent(parts[2]);
            default -> throw new FileSystemException("Uso: find name|content TESTO");
        };
        var results = service.search(strategy);
        if (results.isEmpty()) {
            output.println("Nessun file trovato.");
        }
        results.forEach(file -> {
            var parent = service.parentOf(file.id());
            String directory = service.directoryPath(parent.id());
            String separator = directory.equals("/") ? "" : "/";
            output.printf("%s%s%s (indice %d in %s)%n", directory, separator, file.name(),
                    parent.children().indexOf(file), directory);
        });
    }

    private void refreshPath() {
        try {
            currentPath = service.directoryPath(currentDirectory);
        } catch (FileSystemException error) {
            currentDirectory = 0;
            currentPath = "/";
            output.println("La directory corrente è stata rimossa. Sei tornato alla radice.");
        }
    }

    private void printTree() {
        output.println("/");
        for (var visit : new NodeTraversal(service.root())) {
            if (visit.depth() == 0) {
                continue;
            }
            var node = visit.node();
            int index = service.parentOf(node.id()).children().indexOf(node);
            printNode(index, node, visit.depth() - 1);
        }
    }

    private void printCurrentDirectory() {
        var children = service.directory(currentDirectory).children();
        if (children.isEmpty()) {
            output.println("La directory è vuota.");
        }
        for (int index = 0; index < children.size(); index++) {
            printNode(index, children.get(index), 0);
        }
    }

    private void printNode(int index, FileSystemNode node, int depth) {
        String suffix = node instanceof Directory ? "/" : "";
        output.printf("%s[%d] %s%s%n", "  ".repeat(depth), index, node.name(), suffix);
    }

    private int index(String token) {
        try {
            if (token.matches("[0-9]{1,10}")) {
                return Integer.parseInt(token);
            }
        } catch (NumberFormatException ignored) {
        }
        throw new FileSystemException("Inserisci un indice numerico valido. Usa ls per vedere gli indici.");
    }

    private void require(String[] parts, int length, String usage) {
        if (parts.length < length || (parts.length == length && parts[length - 1].isBlank())) {
            throw new FileSystemException("Mancano argomenti obbligatori. Uso: " + usage);
        }
        if (parts.length > length) {
            throw new FileSystemException("Ci sono argomenti in più. Uso: " + usage);
        }
    }

    private void help() {
        output.println("""

                Virtual File System · Guida ai comandi
                Gli indici partono da 0 in ogni directory. Usa ls per vedere quelli correnti.

                Navigazione
                  ls                    Elenca gli elementi della directory corrente.
                  cd INDICE             Entra nella directory selezionata.
                  cd .. / cd /          Sali di un livello o torna alla radice.
                  pwd                   Mostra il percorso corrente.
                  tree                  Mostra l’albero completo.

                File e directory
                  mkdir NOME            Crea una directory.
                  touch NOME            Crea un file vuoto.
                  cat INDICE            Mostra il contenuto di un file.
                  write INDICE TESTO    Sostituisce il contenuto di un file.
                  clear INDICE          Svuota un file.
                  rm INDICE             Elimina un file o una directory con tutto il suo contenuto.
                  undo                  Annulla l’ultima modifica della sessione.

                Ricerca e riepilogo
                  find name TESTO       Cerca nei nomi dei file.
                  find content TESTO    Cerca nel contenuto dei file.
                  stats                 Conta i file e i caratteri nell’archivio.

                Sessione
                  help                  Mostra questa guida.
                  exit                  Chiude il programma.

                Esempio: se ls mostra [0] appunti.txt, usa cat 0 per leggerlo.
                """);
    }
}
