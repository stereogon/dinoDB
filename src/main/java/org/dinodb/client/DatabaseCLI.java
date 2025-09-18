package org.dinodb.client;

import org.dinodb.protocol.DatabaseCommand;
import org.dinodb.protocol.DatabaseResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Scanner;

/**
 * Command-line interface for DinoDB client
 */
public class DatabaseCLI {
  private static final Logger logger = LoggerFactory.getLogger(DatabaseCLI.class);
  
  private final DatabaseClient client;
  private final Scanner scanner;
  private boolean running = true;
  
  public DatabaseCLI(String host, int port) {
    this.client = new DatabaseClient(host, port);
    this.scanner = new Scanner(System.in);
  }
  
  public void start() {
    try {
      // Connect to server
      client.connect();
      
      // Test connection
      DatabaseResponse pingResponse = client.ping().get();
      if (pingResponse.getResponseType() == DatabaseCommand.ResponseType.SUCCESS) {
        System.out.println("Connected to DinoDB server successfully!");
        System.out.println("Type 'help' for available commands or 'quit' to exit.");
      } else {
        System.err.println("Failed to connect to server: " + pingResponse.getMessage());
        return;
      }
      
      // Main command loop
      while (running) {
        System.out.print("dinodb> ");
        String input = scanner.nextLine().trim();
        
        if (input.isEmpty()) {
          continue;
        }
        
        String[] parts = input.split("\\s+", 3);
        String command = parts[0].toLowerCase();
        
        try {
          switch (command) {
            case "help":
              printHelp();
              break;
            case "put":
              handlePut(parts);
              break;
            case "get":
              handleGet(parts);
              break;
            case "delete":
              handleDelete(parts);
              break;
            case "contains":
              handleContains(parts);
              break;
            case "size":
              handleSize();
              break;
            case "clear":
              handleClear();
              break;
            case "stats":
              handleStats();
              break;
            case "ping":
              handlePing();
              break;
            case "quit":
            case "exit":
              handleQuit();
              break;
            default:
              System.err.println("Unknown command: " + command);
              System.out.println("Type 'help' for available commands.");
          }
        } catch (Exception e) {
          System.err.println("Error executing command: " + e.getMessage());
          logger.error("Error executing command: " + command, e);
        }
      }
      
    } catch (Exception e) {
      System.err.println("Failed to start CLI: " + e.getMessage());
      logger.error("Failed to start CLI", e);
    } finally {
      client.disconnect();
      scanner.close();
    }
  }
  
  private void printHelp() {
    System.out.println("Available commands:");
    System.out.println("  put <key> <value>     - Store a key-value pair");
    System.out.println("  get <key>             - Retrieve a value by key");
    System.out.println("  delete <key>          - Delete a key-value pair");
    System.out.println("  contains <key>        - Check if a key exists");
    System.out.println("  size                  - Get database size");
    System.out.println("  clear                 - Clear the database");
    System.out.println("  stats                 - Get database statistics");
    System.out.println("  ping                  - Test server connection");
    System.out.println("  help                  - Show this help message");
    System.out.println("  quit/exit             - Exit the client");
  }
  
  private void handlePut(String[] parts) throws Exception {
    if (parts.length < 3) {
      System.err.println("Usage: put <key> <value>");
      return;
    }
    
    String key = parts[1];
    String value = parts[2];
    byte[] valueBytes = value.getBytes("UTF-8");
    
    DatabaseResponse response = client.put(key, valueBytes).get();
    printResponse(response);
  }
  
  private void handleGet(String[] parts) throws Exception {
    if (parts.length < 2) {
      System.err.println("Usage: get <key>");
      return;
    }
    
    String key = parts[1];
    DatabaseResponse response = client.get(key).get();
    
    if (response.getResponseType() == DatabaseCommand.ResponseType.FOUND) {
      String value = new String(response.getValue(), "UTF-8");
      System.out.println("Value: " + value);
    } else {
      printResponse(response);
    }
  }
  
  private void handleDelete(String[] parts) throws Exception {
    if (parts.length < 2) {
      System.err.println("Usage: delete <key>");
      return;
    }
    
    String key = parts[1];
    DatabaseResponse response = client.delete(key).get();
    printResponse(response);
  }
  
  private void handleContains(String[] parts) throws Exception {
    if (parts.length < 2) {
      System.err.println("Usage: contains <key>");
      return;
    }
    
    String key = parts[1];
    DatabaseResponse response = client.contains(key).get();
    
    if (response.getResponseType() == DatabaseCommand.ResponseType.FOUND) {
      System.out.println("Key '" + key + "' exists");
    } else if (response.getResponseType() == DatabaseCommand.ResponseType.NOT_FOUND) {
      System.out.println("Key '" + key + "' does not exist");
    } else {
      printResponse(response);
    }
  }
  
  private void handleSize() throws Exception {
    DatabaseResponse response = client.size().get();
    
    if (response.getResponseType() == DatabaseCommand.ResponseType.SUCCESS) {
      System.out.println(response.getMessage());
      if (response.getStats() != null) {
        printStats(response.getStats());
      }
    } else {
      printResponse(response);
    }
  }
  
  private void handleClear() throws Exception {
    System.out.print("Are you sure you want to clear the database? (y/N): ");
    String confirmation = scanner.nextLine().trim().toLowerCase();
    
    if (confirmation.equals("y") || confirmation.equals("yes")) {
      DatabaseResponse response = client.clear().get();
      printResponse(response);
    } else {
      System.out.println("Clear operation cancelled.");
    }
  }
  
  private void handleStats() throws Exception {
    DatabaseResponse response = client.stats().get();
    
    if (response.getResponseType() == DatabaseCommand.ResponseType.SUCCESS) {
      System.out.println(response.getMessage());
      if (response.getStats() != null) {
        printStats(response.getStats());
      }
    } else {
      printResponse(response);
    }
  }
  
  private void handlePing() throws Exception {
    DatabaseResponse response = client.ping().get();
    printResponse(response);
  }
  
  private void handleQuit() throws Exception {
    DatabaseResponse response = client.quit().get();
    printResponse(response);
    running = false;
  }
  
  private void printResponse(DatabaseResponse response) {
    System.out.println("[" + response.getResponseType() + "] " + response.getMessage());
  }
  
  private void printStats(Map<String, Object> stats) {
    System.out.println("Database Statistics:");
    for (Map.Entry<String, Object> entry : stats.entrySet()) {
      System.out.println("  " + entry.getKey() + ": " + entry.getValue());
    }
  }
  
  public static void main(String[] args) {
    String host = "localhost";
    int port = 8080;
    
    // Parse command line arguments
    if (args.length > 0) {
      host = args[0];
    }
    if (args.length > 1) {
      try {
        port = Integer.parseInt(args[1]);
      } catch (NumberFormatException e) {
        System.err.println("Invalid port number: " + args[1]);
        System.exit(1);
      }
    }
    
    System.out.println("DinoDB Client");
    System.out.println("Connecting to " + host + ":" + port);
    
    DatabaseCLI cli = new DatabaseCLI(host, port);
    cli.start();
  }
}
