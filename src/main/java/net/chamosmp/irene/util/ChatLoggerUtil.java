package net.chamosmp.irene.util;

import net.chamosmp.sqdlib.paper.util.LoggerUtil;
import net.chamosmp.sqdlib.util.LogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ChatLoggerUtil {

    private static final PlainTextComponentSerializer PLAIN_TEXT_COMPONENT_SERIALIZER = PlainTextComponentSerializer.plainText();

    private static final ExecutorService IO_EXECUTOR =
            Executors.newVirtualThreadPerTaskExecutor();

    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, getClass().toString());
        t.setDaemon(true);
        return t;
    });

    private final Plugin plugin;

    private volatile Path file;

    private volatile boolean isEnabled;

    public ChatLoggerUtil(Plugin plugin) {
        this.plugin = plugin;
        this.isEnabled = plugin.getConfig().getBoolean("logging");

        createFile();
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

    private void append(String format, Component fullMessage) {
        if (!isEnabled) {
            return;
        }

        Path current = file;
        if (current == null) {
            return;
        }

        String line = String.format(
                format,
                Instant.now(),
                PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(fullMessage)
        );

        try {
            writer.execute(() -> {
                try {
                    Files.writeString(
                            current, line,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND
                    );
                } catch (Exception e) {
                    LoggerUtil.log(LogType.WARNING, "Failed to write chat log: " + e.getMessage());
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The plugin is shutting down.
        }
    }

    public void remote(Component fullMessage) {
        append("[REMOTE] [%s] - %s\n", fullMessage);
    }

    public void normal(Component fullMessage) {
        append("[%s] - %s\n", fullMessage);
    }

    public void close() {
        writer.shutdown();
        try {
            // noinspection all
            writer.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        Path current = file;
        if (current != null) {
            zip(current);
        }
    }
}
