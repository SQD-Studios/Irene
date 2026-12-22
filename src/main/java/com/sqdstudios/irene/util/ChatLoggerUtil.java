package com.sqdstudios.irene.util;

import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.plugin.Plugin;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ChatLoggerUtil implements ConfigReloadable {

    private static final PlainTextComponentSerializer PLAIN_TEXT_COMPONENT_SERIALIZER = PlainTextComponentSerializer.plainText();
    private static final int MAX_QUEUE_SIZE = 16384;
    private static final int MAX_BATCH_SIZE = 256;

    private static final ExecutorService IO_EXECUTOR =
            Executors.newVirtualThreadPerTaskExecutor();

    private final BlockingQueue<LogEntry> queue = new LinkedBlockingQueue<>(MAX_QUEUE_SIZE);
    private final AtomicLong droppedEntries = new AtomicLong();
    private final Plugin plugin;
    private final Thread writerThread;

    private volatile Path file;
    private volatile boolean isEnabled;
    private volatile boolean accepting = true;
    private volatile boolean shutdown;

    public ChatLoggerUtil(Plugin plugin) {
        this.plugin = plugin;
        this.isEnabled = plugin.getConfig().getBoolean("logging");

        createFile();

        this.writerThread = new Thread(this::writerLoop, getClass().getSimpleName() + "-writer");
        this.writerThread.setDaemon(true);
        this.writerThread.start();
    }

    public void reload() {
        this.isEnabled = plugin.getConfig().getBoolean("logging");
    }

    private void createFile() {
        Path logPath = plugin.getDataFolder().toPath().resolve("logs");
        // noinspection all
        logPath.toFile().mkdirs();

        Path newFile = logPath.resolve(Instant.now().toString().replace(':', '-') + ".log");
        this.file = newFile;
        zipFailedShutdown(logPath, newFile);
    }

    private void zipFailedShutdown(Path logPath, Path currentFile) {
        CompletableFuture.runAsync(() -> {
            try (Stream<Path> stream = Files.list(logPath)) {
                stream.filter(path -> !path.equals(currentFile)).forEach(path -> {
                    if (path.getFileName().toString().endsWith(".log")) {
                        zip(path);
                    }
                });
            } catch (IOException e) {
                LoggerUtil.log(LogType.WARNING, "Failed to list old chat logs: " + e.getMessage());
            }
        }, IO_EXECUTOR);
    }

    private void zip(Path path) {
        if (path == null || !Files.exists(path)) {
            return;
        }

        Path zipFile = Path.of(path.toString().replace(".log", ".zip"));
        try (ZipOutputStream zos = new ZipOutputStream(
                Files.newOutputStream(zipFile))) {

            zos.putNextEntry(new ZipEntry(path.getFileName().toString()));
            Files.copy(path, zos);
            zos.closeEntry();

        } catch (IOException e) {
            LoggerUtil.log(LogType.WARNING, "Failed to zip log file, will do it on next startup: " + e.getMessage());
            return;
        }

        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LoggerUtil.log(LogType.WARNING, "Failed to delete zipped chat log: " + e.getMessage());
        }
    }

    private void writerLoop() {
        BufferedWriter writer = null;
        List<LogEntry> batch = new ArrayList<>(MAX_BATCH_SIZE);
        try {
            while (true) {
                LogEntry first;
                try {
                    first = queue.poll(250, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    if (shutdown && queue.isEmpty()) {
                        break;
                    }
                    continue;
                }
                if (first == null) {
                    if (shutdown && queue.isEmpty()) {
                        break;
                    }
                    continue;
                }

                batch.clear();
                batch.add(first);
                queue.drainTo(batch, MAX_BATCH_SIZE - 1);

                Path current = file;
                if (current == null) {
                    continue;
                }

                try {
                    if (writer == null) {
                        writer = Files.newBufferedWriter(
                                current,
                                StandardCharsets.UTF_8,
                                StandardOpenOption.CREATE,
                                StandardOpenOption.APPEND
                        );
                    }
                    for (LogEntry entry : batch) {
                        writer.write(formatLine(entry));
                    }
                    writer.flush();
                } catch (Exception e) {
                    closeQuietly(writer);
                    writer = null;
                    LoggerUtil.log(LogType.WARNING, "Failed to write chat log: " + e.getMessage());
                }
            }
        } finally {
            closeQuietly(writer);
        }
    }

    private static String formatLine(LogEntry entry) {
        String format = entry.remote() ? "[REMOTE] [%s] - %s\n" : "[%s] - %s\n";
        return String.format(
                format,
                entry.timestamp(),
                PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(entry.message())
        );
    }

    private static void closeQuietly(BufferedWriter writer) {
        if (writer == null) {
            return;
        }
        try {
            writer.close();
        } catch (IOException ignored) {
        }
    }

    private void append(boolean remote, Component fullMessage) {
        if (!isEnabled || !accepting) {
            return;
        }

        if (file == null) {
            return;
        }

        if (!queue.offer(new LogEntry(remote, Instant.now(), fullMessage))) {
            long dropped = droppedEntries.incrementAndGet();
            if ((dropped & (dropped - 1)) == 0) {
                LoggerUtil.log(LogType.WARNING, "Chat log queue is full; dropped " + dropped + " log entries.");
            }
        }
    }

    public void remote(Component fullMessage) {
        append(true, fullMessage);
    }

    public void normal(Component fullMessage) {
        append(false, fullMessage);
    }

    public void close() {
        accepting = false;
        shutdown = true;
        writerThread.interrupt();
        try {
            writerThread.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        Path current = file;
        if (current != null) {
            zip(current);
        }
    }

    private record LogEntry(boolean remote, Instant timestamp, Component message) {
    }
}
