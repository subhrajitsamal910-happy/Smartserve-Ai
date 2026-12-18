package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Assumptions;
import org.springframework.mock.web.MockMultipartFile;

import com.smartserve.exception.InvalidDocumentException;

class LocalSecureFileStorageServiceTest {
    @TempDir Path tempDirectory;

    @Test
    void rejectsTraversalOutsidePrivateRoot() throws Exception {
        Path privateRoot = Files.createDirectory(tempDirectory.resolve("private"));
        Path outside = Files.createDirectory(tempDirectory.resolve("outside"));
        Path protectedFile = Files.writeString(outside.resolve("sensitive.txt"), "keep");
        LocalSecureFileStorageService storage = new LocalSecureFileStorageService(privateRoot.toString());
        MockMultipartFile pdf = new MockMultipartFile("file", "proof.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        assertThrows(InvalidDocumentException.class, () -> storage.storePrivate(pdf, "../outside"));
        storage.delete("../outside/sensitive.txt");
        assertTrue(Files.exists(protectedFile));
    }

    @Test
    void rejectsUploadAndDeleteThroughSymlinkOutsidePrivateRoot() throws Exception {
        Path privateRoot = Files.createDirectory(tempDirectory.resolve("private"));
        Path outside = Files.createDirectory(tempDirectory.resolve("outside"));
        Path protectedFile = Files.writeString(outside.resolve("sensitive.txt"), "keep");
        try {
            Files.createSymbolicLink(privateRoot.resolve("escape"), outside);
        } catch (UnsupportedOperationException | IOException | SecurityException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable in this test environment.");
        }

        LocalSecureFileStorageService storage = new LocalSecureFileStorageService(privateRoot.toString());
        storage.delete("escape/sensitive.txt");
        assertTrue(Files.exists(protectedFile), "delete must not escape the storage root through a symlink");

        MockMultipartFile pdf = new MockMultipartFile("file", "proof.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        assertThrows(InvalidDocumentException.class, () -> storage.storePrivate(pdf, "escape"));
        assertTrue(Files.exists(protectedFile));
    }
}
