# Virtual File System

Applicazione Java SE 17 da terminale. Permette di creare directory annidate e file di testo, leggerli e modificarli, cercare per nome o contenuto, calcolare statistiche, rimuovere sottoalberi e annullare l’ultima modifica della sessione. I comandi usano gli indici dei figli della directory corrente, da 0 in poi. Internamente ogni nodo conserva un ID persistente.

I nomi appartengono all’albero virtuale. L’applicazione salva l’intero stato nel file locale `virtual-fs.dat`, nella directory di avvio.

## Avvio

Servono JDK 17 o superiore e Maven 3.9. Dalla directory del progetto, esegui:

```sh
mvn clean package
java -jar target/virtual-fs-1.0.0.jar
```

Per eseguire solo i test usa `mvn test`. La prima build può richiedere il download delle dipendenze Maven. Il JAR richiede soltanto Java per l’esecuzione. Per usare un archivio vuoto, avvia il JAR tramite il suo percorso assoluto da una directory di lavoro nuova e scrivibile.

## Demo

Questi comandi assumono un archivio vuoto. `mkdir` e `touch` operano nella directory corrente.

```text
mkdir Università
cd 0
mkdir OOP
cd 0
touch Appunti Java.md
write 0 Una directory contiene nodi
tree
stats
find name java
find content Directory
cat 0
cd ..
rm 0
undo
tree
ls
cat 999
exit
```

Dopo `rm 0` e `undo`, `tree` mostra il sottoalbero OOP ripristinato. Riavvia il programma ed esegui `tree` per verificare la persistenza.

Il prompt mostra il percorso virtuale, per esempio `vfs:/Università/OOP>`. Usa `ls` per vedere gli indici nella directory corrente, `cd INDICE` per entrare, `cd ..` per salire e `cd /` per tornare alla radice. `pwd` stampa il percorso corrente. Ogni directory conta i propri figli a partire da 0, includendo file e sottodirectory. Se rimuovi un elemento, gli indici dei figli successivi scorrono. `find` mostra il percorso del file e il suo indice nella directory che lo contiene.

## Struttura dei package

I sorgenti sono in `src/main/java/it/virtualfs`. `Main` collega terminale, servizio e persistenza.

| Package | Responsabilità |
| --- | --- |
| `cli` | Interfaccia da terminale, parsing dei comandi e indici locali. |
| `model` | Nodi del Composite, stato immutabile e iteratore dell’albero. |
| `factory` | Creazione di file e directory tramite `NodeFactory`. |
| `service` | Operazioni sul file system, salvataggio delle modifiche e annullamento. |
| `repository` | Interfaccia generica per caricare e salvare lo stato. |
| `repository.file` | Implementazione binaria che legge e scrive `virtual-fs.dat`. |
| `search` | Strategy per la ricerca per nome o contenuto. |
| `validation` | Normalizzazione e validazione di nomi, query e contenuti. |
| `error` | Eccezioni applicative ed Exception Shielding. |

I test seguono i package di `cli`, `service` e `repository.file` sotto `src/test/java`.

## Diagramma architetturale

```mermaid
flowchart TD
    Main["Main / ConsoleClient"]
    Shield["ExceptionShield"]
    Service["FileSystemService"]
    Factory["NodeFactory"]
    Sanitizer["InputSanitizer"]
    Model["FileSystemNode / File / Directory"]
    Iterator["NodeTraversal"]
    Repository["Repository di FileSystemState"]
    Storage["BinaryFileRepository"]
    Archive["virtual-fs.dat"]

    Main --> Shield
    Shield -->|esegue il comando| Service
    Service --> Factory
    Factory --> Sanitizer
    Service --> Model
    Service --> Iterator
    Iterator --> Model
    Service --> Repository
    Storage -. implementa .-> Repository
    Storage --> Factory
    Storage --> Archive
```

`Main` collega le implementazioni e avvia il client. Il client interpreta i comandi, lo shield traduce gli errori, il servizio applica le regole e chiede al repository di salvare lo stato. L’implementazione binaria gestisce l’I/O su disco. La factory usa lo stesso sanitizzatore sia per i nodi creati durante la sessione sia per quelli letti dall’archivio.

## Diagramma UML delle classi

```mermaid
classDiagram
    direction LR
    class FileSystemNode {
        <<interface>>
        +id() int
        +name() String
        +fileCount() int
        +characterCount() long
    }
    class Directory
    class File
    class NodeFactory
    class InputSanitizer
    class NodeTraversal {
        +iterator() Iterator
    }
    class FileSystemService
    class FileSystemState
    class SearchStrategy {
        <<interface>>
        +matches(File file) boolean
    }
    class Repository~T~ {
        <<interface>>
        +load() Optional~T~
        +save(T state)
    }
    class BinaryFileRepository
    class ConsoleClient
    class ExceptionShield
    FileSystemNode <|.. Directory
    FileSystemNode <|.. File
    Directory "1" *-- "0..*" FileSystemNode : figli
    FileSystemState *-- Directory : radice
    FileSystemService --> FileSystemState : corrente e precedente
    FileSystemService --> NodeFactory
    FileSystemService --> NodeTraversal
    FileSystemService --> SearchStrategy
    FileSystemService --> Repository
    NodeFactory ..> InputSanitizer
    NodeFactory ..> FileSystemNode
    NodeTraversal --> FileSystemNode
    BinaryFileRepository ..|> Repository
    BinaryFileRepository --> NodeFactory
    ConsoleClient --> ExceptionShield
    ConsoleClient --> FileSystemService
```

## Pattern obbligatori

| Pattern | Dove si vede | Motivazione |
| --- | --- | --- |
| Factory | `NodeFactory.create` sceglie il tipo per `mkdir` e `touch`. I metodi `file` e `directory` sono usati anche nel caricamento. | I punti in cui entrano nuovi dati applicano le stesse regole per nomi e contenuti. Una semplice factory basta per due tipi di nodo. |
| Composite | `Directory` contiene una lista di `FileSystemNode`. `File` e `Directory` espongono gli stessi metodi per le statistiche. | La directory somma il risultato dei figli. Le statistiche della radice coprono tutto l’albero con la stessa operazione usata su una singola directory. |
| Iterator | `NodeTraversal` produce visite con nodo e profondità in ordine DFS preordine. | `tree`, la ricerca degli ID, la validazione e i filtri condividono la visita. Una pila di iteratori evita di creare prima una lista piatta di tutti i nodi. |
| Exception Shielding | `ExceptionShield.execute` avvolge l’avvio e i comandi. | Gli errori attesi usano testi definiti dall’applicazione. Le eccezioni I/O e quelle impreviste producono messaggi per l’utente e registrano solo la categoria tecnica. |

## Tecnologie e scelte

| Elemento | Utilizzo |
| --- | --- |
| Collections Framework | `List` mantiene l’ordine dei figli, `ArrayDeque` gestisce la visita e `HashSet` controlla gli ID e i nomi duplicati nell’archivio. |
| Generics | `Repository<T>` dichiara il tipo dello stato persistito. `Iterable<NodeTraversal.Visit>` rende esplicito il tipo prodotto dalla visita. |
| Java I/O | `BufferedReader` legge il terminale. `DataInputStream` e `DataOutputStream` leggono e scrivono un formato binario con intestazione e tipi espliciti. |
| Logging | `java.util.logging` distingue gli errori I/O dagli errori applicativi. Messaggi e log sono privi di contenuti dei file, percorsi diagnostici e stack trace. |
| JUnit 5 e Mockito | I test coprono modello, servizio, persistenza e client. Mockito simula un guasto di scrittura per verificare che lo stato e l’annullamento restino coerenti. |
| Strategy, Stream API e lambda | `find name` e `find content` scelgono una `SearchStrategy`. Il servizio usa lo stesso stream di file e applica il predicato ricevuto. |
| Inversion of Control | `Main` costruisce e inietta repository e factory. I test possono sostituire il repository senza modificare il servizio. |
| Memento | Il servizio conserva lo stato immutabile precedente a una modifica riuscita. `undo` salva la vecchia radice mantenendo il contatore corrente, così gli ID annullati non vengono riutilizzati. |

### Invarianti e gestione dei guasti

I record del modello sono immutabili e ogni directory copia la lista dei figli. Un nuovo stato viene salvato prima di essere pubblicato in memoria. Il repository scrive in un file temporaneo nella stessa directory e sostituisce l’archivio con uno spostamento atomico. Se il salvataggio fallisce, il servizio mantiene lo stato e il memento precedenti. Un archivio illeggibile interrompe l’avvio e resta disponibile per il recupero.

Il sanitizzatore normalizza i testi in NFC, limita nomi e query a 80 caratteri Unicode e i contenuti a 2.000, e rifiuta caratteri di controllo e di formato. I nomi escludono separatori, `.` e `..`. Il caricamento riconosce l’intestazione del formato e controlla dimensione, tipi, profondità e unicità. La CLI valida gli indici locali prima di risolverli negli ID interni. L’applicazione funziona in locale e non richiede credenziali.

## Limiti e sviluppi possibili

- Supporta file di testo su una riga, al massimo 1.000 nodi inclusa la radice e 12 livelli sotto di essa. I contenuti vengono riscritti con l’intero archivio a ogni modifica.
- L’archivio è destinato a una sola istanza per volta. Lo spostamento atomico richiede un file system che lo supporti. Il formato binario non cifra il contenuto.
- L’annullamento copre l’ultima modifica riuscita della sessione. Il memento vive in memoria e il successivo riavvio parte con una cronologia vuota.
- Estensioni possibili sono contenuti multilinea, rinomina e spostamento di nodi, cronologia a più passi e coordinamento tra processi.
