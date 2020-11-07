package samuelpalmer.autorefreshrate;

import android.content.Context;

import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ShellCommandRunner {

    /**
     * Runs the given shell command through ADB. Returns all output text from the command.
     */
    public static String run(Context context, String shellCommand) {
        AdbCrypto crypto = Adb.getAdbCrypto(context);

        AtomicReference<String> commandOutput = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);

        Thread thread = new Thread(() -> {
            try (Socket socket = new Socket("localhost", 5555)) {
                try (AdbConnection connection = AdbConnection.create(socket, crypto)) {
                    connection.connect();

                    // Send ADB command
                    try (AdbStream stream = connection.open("shell:" + shellCommand)) {
                        // Start processing response data
                        StringBuilder buffer = new StringBuilder();

                        while (!stream.isClosed()) {
                            // Reading the next chunk of data
                            byte[] chunkBytes;
                            try {
                                chunkBytes = stream.read();
                            } catch (IOException e) {
                                // The stream has closed, so we're all done
                                break;
                            }

                            // Decoding chunk
                            String chunkText = new String(chunkBytes, StandardCharsets.UTF_8); // Not sure if this is the right encoding, but it's not important
                            buffer.append(chunkText);
                        }

                        commandOutput.set(buffer.toString().trim());
                    }
                }
            } catch (IOException e) {
                throw new RuntimeException("ADB comms error", e);
            } catch (InterruptedException e) {
                throw new RuntimeException("Unexpectedly interrupted while running shell command", e);
            }

            latch.countDown();
        });

        thread.start();

        try {
            boolean finished = latch.await(10, TimeUnit.SECONDS);
            if (!finished)
                throw new RuntimeException("Shell command took too long");

            thread.join();
        } catch (InterruptedException e) {
            throw new RuntimeException("Unexpectedly interrupted while waiting for shell command", e);
        }

        return commandOutput.get();
    }

    private ShellCommandRunner() {}

}
