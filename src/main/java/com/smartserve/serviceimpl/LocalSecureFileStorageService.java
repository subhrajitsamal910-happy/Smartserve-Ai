package com.smartserve.serviceimpl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.exception.InvalidDocumentException;
import com.smartserve.service.SecureFileStorageService;

@Service
public class LocalSecureFileStorageService implements SecureFileStorageService {
    private final Path root;

    public LocalSecureFileStorageService(@Value("${smartserve.storage.local-root}") String root) throws IOException {
        this.root = Paths.get(root).toAbsolutePath().normalize();
        Files.createDirectories(this.root);
    }

    @Override
    public String storePrivate(MultipartFile file, String category) throws Exception {
        if (file == null || file.isEmpty()) throw new InvalidDocumentException("Required file is missing.");
        String originalName = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String extension = getExtension(originalName).toLowerCase(java.util.Locale.ROOT);
        Set<String> allowed = Set.of(".jpg", ".jpeg", ".png", ".pdf");
        if (!allowed.contains(extension)) throw new InvalidDocumentException("Unsupported file format.");
        if (file.getSize() > 10 * 1024 * 1024) throw new InvalidDocumentException("File exceeds the 10 MB limit.");

        byte[] bytes = file.getBytes();
        validateActualContent(bytes, extension);

        Path categoryPath = root.resolve(category).normalize();
        if (!categoryPath.startsWith(root)) throw new InvalidDocumentException("Invalid storage path.");
        Files.createDirectories(categoryPath);
        Path realRoot = root.toRealPath();
        Path realCategoryPath = categoryPath.toRealPath();
        if (!realCategoryPath.startsWith(realRoot)) throw new InvalidDocumentException("Invalid storage path.");
        String safeName = UUID.randomUUID() + extension;
        Path target = realCategoryPath.resolve(safeName).normalize();
        if (!target.startsWith(realRoot)) throw new InvalidDocumentException("Invalid storage path.");
        Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return realRoot.relativize(target).toString().replace("\\", "/");
    }

    @Override
    public byte[] readPrivate(String storageReference) throws IOException {
        if (storageReference == null || storageReference.isBlank()) throw new IOException("Stored file is unavailable.");
        Path target = root.resolve(storageReference).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Stored file is unavailable.");
        }
        Path realRoot = root.toRealPath();
        Path realTarget = target.toRealPath();
        if (!realTarget.startsWith(realRoot)) throw new IOException("Stored file is unavailable.");
        return Files.readAllBytes(realTarget);
    }

    @Override
    public void delete(String storageReference) {
        if (storageReference == null || storageReference.isBlank()) return;
        try {
            Path target = root.resolve(storageReference).normalize();
            if (!target.startsWith(root) || target.getParent() == null) return;
            Path realRoot = root.toRealPath();
            Path realParent = target.getParent().toRealPath();
            if (!realParent.startsWith(realRoot)) return;
            Path safeTarget = realParent.resolve(target.getFileName()).normalize();
            if (safeTarget.startsWith(realRoot)) Files.deleteIfExists(safeTarget);
        } catch (IOException ignored) { }
    }

    private void validateActualContent(byte[] bytes, String extension) {
        boolean jpg = bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
        boolean png = bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50
                && bytes[2] == 0x4e && bytes[3] == 0x47 && bytes[4] == 0x0d
                && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a;
        boolean pdf = bytes.length >= 4 && bytes[0] == 37 && bytes[1] == 80 && bytes[2] == 68 && bytes[3] == 70;
        if (".jpg".equals(extension) || ".jpeg".equals(extension)) {
            if (!jpg) throw new InvalidDocumentException("Uploaded file is not a valid JPEG image.");
        } else if (".png".equals(extension)) {
            if (!png) throw new InvalidDocumentException("Uploaded file is not a valid PNG image.");
        } else if (!pdf) throw new InvalidDocumentException("Uploaded file is not a valid PDF document.");
    }

    private String getExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : "";
    }
}