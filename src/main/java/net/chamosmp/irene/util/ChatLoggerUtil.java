package net.chamosmp.irene.util;

import net.chamosmp.sqdlib.paper.util.LoggerUtil;
import net.chamosmp.sqdlib.util.LogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ChatLoggerUtil {

    private static final ExecutorService IO_EXECUTOR =
            Executors.newVirtualThreadPerTaskExecutor();

    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "log-writer");
        t.setDaemon(true);
        return t;
    });

    private final Plugin plugin;

    private volatile Path file;

    private boolean isEnabled;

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
        zipFailedShutdown(logPath).whenComplete((_, _) -> file = logPath.resolve(Instant.now().toString().replace(':', '-') + ".log"));
    }

    private CompletableFuture<Void> zipFailedShutdown(Path logPath) {
        return CompletableFuture.runAsync(() -> {
            try (Stream<Path> stream = Files.list(logPath)) {
                stream.forEach(path -> {
                    if (path.getFileName().toString().endsWith(".log")) {
                        zip(path);
                    }
                });
            } catch (IOException e) {
                // noinspection all
                e.printStackTrace();
            }
        }, IO_EXECUTOR);
    }

    private void zip(Path path) {
        CompletableFuture.supplyAsync(() -> {
            Path zipFile = Path.of(path.toString().replace(".log", ".zip"));
            try (ZipOutputStream zos = new ZipOutputStream(
                    Files.newOutputStream(zipFile))) {

                zos.putNextEntry(new ZipEntry(path.getFileName().toString()));
                Files.copy(path, zos);
                zos.closeEntry();

            } catch (IOException e) {
                LoggerUtil.log(LogType.INFO, "Failed to zip log file, will do it on next startup");
                throw new UncheckedIOException(e);
            }
            // noinspection all
            path.toFile().delete();
            return zipFile;
        }, IO_EXECUTOR).whenComplete((_, _) -> {
        });
    }

    private void append(String format, Component fullMessage) {
        String line = String.format(
                format,
                Instant.now(),
                PlainTextComponentSerializer.plainText().serialize(fullMessage)
        );

        CompletableFuture.runAsync(() -> {
            try {
                Files.writeString(
                        file, line,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND
                );
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, writer).exceptionally(ex -> {
            // noinspection all
            ex.printStackTrace();
            return null;
        });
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
        zip(file);
    }
}
