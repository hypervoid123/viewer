package lhs.finalproject;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import java.net.InetSocketAddress;

/**
 * Receives zipped scanes from an iPhone via the Apple Shortcuts app
 * Saves the received file on the local machine
 * Extracts the received images
 * Communicates back to iPhone for success/failure in upload process
 */
public class BatchImageServer {
    //port number for server
    private static final int PORT = 5001;
    //host address
    private static final String HOST = "0.0.0.0";

    //starts server (needs to run to recieve)
    public static void main(String[] args) {
        try {
            startServer();
        }
        catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Creates and starts the BatchImageServer to listen for incoming POST requests containing zipped images.
     * @throws IOException
     */
    public static void startServer() throws IOException {
        InetSocketAddress address = new InetSocketAddress(HOST, PORT);
        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/upload_batch", new BatchHandler());
        server.setExecutor(null);
        printStartupMessage();
        server.start();
    }

    /**
     * Startup message to indicate that the server is running and listening for
     * incoming batch uploads via the local network.
     */
    public static void printStartupMessage() {
        System.out.println("server started");
        System.out.println("Waiting for batch upload...");
    }

    /**
     * Receives the zip file and saves them onto the local device
     * Extracts the images from the zip file and saves them in a new directory.
     */
    public static class BatchHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {

            String requestMethod = exchange.getRequestMethod();
            //accepts POST requests only
            if (requestMethod.equals("POST")) {
                InputStream inputStream = exchange.getRequestBody();
                String folderName = createFolderName();
                File directory = createDirectory(folderName);
                File zipFile = new File(directory, "upload.zip");
                saveZipFile(inputStream, zipFile);
                System.out.println("Success! Saved in: " + folderName);
                sendResponse(exchange,200,"batch recieved! :)");
            }
            else {
                sendResponse(exchange,405,"Only POST requests are allowed :(");
            }
        }

        /**
         * Creates a unique folder name with time information (in milliseconds)
         * to ensure that each batch upload is saved in a separate directory, with a unique name.
         * @return
         */ 
        public String createFolderName() {
            long time = System.currentTimeMillis();
            return "scan_" + time;
        }

        /**
         * Creates a new directory in the user's "Downloads" folder with the specified folder name in MacOS.
         * @param folderName
         * @return
         */
        public File createDirectory(String folderName) {
            String downloads = System.getProperty("user.home") + "/Downloads/" + folderName;
            File directory = new File(downloads);
            directory.mkdir();
            return directory;
        }

        /**
         * Saves and extracts received zip file
         */
        public void saveZipFile(InputStream inputStream, File zipFile) throws IOException {
            //zip file saved from iPhone
            try (FileOutputStream outputStream = new FileOutputStream(zipFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                }
            }

            //unzips
            Unzipper.unzip(zipFile, zipFile.getParentFile());

            System.out.println("finsihed extracting!");
        }

        /**
         * Sends a reply to iPhone indicating upload process has been successfully completed, or if there was an error.
         * @param exchange
         * @param statusCode
         * @param response
         * @throws IOException
         */
        public void sendResponse(HttpExchange exchange,int statusCode,String response) throws IOException {
            byte[] responseBytes = response.getBytes();
            exchange.sendResponseHeaders(statusCode,responseBytes.length);
            exchange.getResponseBody().write(responseBytes);
            exchange.getResponseBody().close();
        }
    }
}
