package com.smartserve.serviceimpl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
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
        String safeName = UUID.randomUUID() + extension;
        Path target = categoryPath.resolve(safeName).normalize();
        Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        return root.relativize(target).toString().replace("\\", "/");
    }

    @Override
    public void delete(String storageReference) {
        if (storageReference == null) return;
        try {
            Path target = root.resolve(storageReference).normalize();
            if (target.startsWith(root)) Files.deleteIfExists(target);
        } catch (IOException ignored) { }
    }

    private void validateActualContent(byte[] bytes, String extension) {
        boolean jpg = bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
        boolean png = bytes.length >= 8 && bytes[0] == -119 && bytes[1] == 80 && bytes[2] == 78 && bytes[3] == 71;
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