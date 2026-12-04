package com.jobflow.platform.file;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class LocalFileStorage {

    private final Path root;
    private final FileStorageProperties properties;

    public LocalFileStorage(FileStorageProperties properties) {
        this.properties = properties;
        this.root = Path.of(properties.getUploadDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        }
        catch (IOException ex) {
            throw new IllegalStateException("Cannot create upload directory: " + root, ex);
        }
    }

    public Path root() {
        return root;
    }

    public long maxSizeBytes() {
        return properties.getMaxSizeBytes();
    }

    public List<String> allowedExtensions() {
        return List.copyOf(properties.getAllowedExtensions());
    }

    public Path resolve(String storedName) {
        Path resolved = root.resolve(storedName).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("Invalid stored file name");
        }
        return resolved;
    }

    public Path store(String relativePath, InputStream content) throws IOException {
        Path target = resolve(relativePath);
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    public boolean delete(String storedName) {
        try {
            return Files.deleteIfExists(resolve(storedName));
        }
        catch (IOException ex) {
            return false;
        }
    }
}
