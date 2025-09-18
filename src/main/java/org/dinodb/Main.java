package org.dinodb;

import org.dinodb.client.DatabaseCLI;
import org.dinodb.server.DatabaseServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger logger = LoggerFactory.getLogger(Main.class);

  public static void main(String[] args) {
    System.out.println("Welcome to DinoDb!");

    if (args.length == 0) {
      printUsage();
      return;
    }

    String mode = args[0].toLowerCase();

    switch (mode) {
      case "server":
        startServer(args);
        break;
      case "client":
        startClient(args);
        break;
      case "demo":
        startDemo();
        break;
      default:
        System.err.println("Unknown mode: " + mode);
        printUsage();
    }
  }

  private static void printUsage() {
    System.out.println("Usage:");
    System.out.println(
        "  java -jar dinodb.jar server [dataDir] [port]     - Start database server");
    System.out.println(
        "  java -jar dinodb.jar client [host] [port]         - Start database client");
    System.out.println("  java -jar dinodb.jar demo                         - Run demo mode");
    System.out.println();
    System.out.println("Examples:");
    System.out.println(
        "  java -jar dinodb.jar server data 8080            - Start server on port 8080");
    System.out.println("  java -jar dinodb.jar client localhost 8080       - Connect to server");
    System.out.println("  java -jar dinodb.jar demo                         - Run embedded demo");
  }

  private static void startServer(String[] args) {
    try {
      String dataDir = (args.length > 1) ? args[1] : "data";
      if (args.length > 2) {
        System.setProperty("port", args[2]);
      }

      // Create default configuration
      org.dinodb.storage.LSMConfig config =
          org.dinodb.storage.LSMConfig.builder()
              .memtableMaxSize(1000)
              .memtableMaxAgeMs(300000) // 5 minutes
              .enableTimeBasedFlush(true)
              .maxSSTablesL0(4)
              .maxSSTablesL1(10)
              .maxSSTablesL2(20)
              .enableCompaction(true)
              .compactionIntervalMs(60000) // 1 minute
              .maxCompactionThreads(2)
              .build();

      DatabaseServer server = new DatabaseServer(dataDir, config);
      server.start();

    } catch (Exception e) {
      logger.error("Failed to start server", e);
      System.exit(1);
    }
  }

  private static void startClient(String[] args) {
    String host = (args.length > 1) ? args[1] : "localhost";
    int port = (args.length > 2) ? Integer.parseInt(args[2]) : 8080;

    DatabaseCLI cli = new DatabaseCLI(host, port);
    cli.start();
  }

  private static void startDemo() {
    System.out.println("Starting DinoDb Demo Mode...");
    System.out.println("This will run a simple embedded demo of the LSM Tree.");
    System.out.println("For client-server mode, use: java -jar dinodb.jar server");
    System.out.println();

    // Run the original demo code
    runEmbeddedDemo();
  }

  private static void runEmbeddedDemo() {
    try {
      // This would contain the original demo code
      System.out.println("Embedded demo would run here...");
      System.out.println("Use 'server' mode to start the database server");
      System.out.println("Use 'client' mode to connect to the server");

    } catch (Exception e) {
      logger.error("Demo failed", e);
    }
  }
}
