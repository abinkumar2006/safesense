package com.safesense.service;

import com.safesense.config.AppProperties;
import com.safesense.exception.ApiException;
import com.safesense.model.UploadedFile;
import com.safesense.repository.UploadedFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Validates and stores report photos. Photos are saved in the database (so they survive restarts on hosts
 * with a temporary disk) and served from /uploads/{name}; older photos saved on disk are still served.
 */
@Service
public class FileStorageService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Map<String, String> ALLOWED = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("^[a-f0-9-]{36}\\.(jpg|png|webp)$");

    private final Path root;
    private final UploadedFileRepository files;

    public FileStorageService(AppProperties props, UploadedFileRepository files) {
        String dir = props.uploadDir() == null || props.uploadDir().isBlank() ? "./uploads" : props.uploadDir();
        this.root = Path.of(dir).toAbsolutePath().normalize();
        this.files = files;
    }

    public record StoredFile(String fileName, String url, String contentType, long size) { }

    public StoredFile storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Please choose a photo to upload");
        if (file.getSize() > MAX_BYTES) throw ApiException.badRequest("Photo is too large. The maximum size is 5 MB.");
        String declared = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String ext = ALLOWED.get(declared);
        if (ext == null) throw ApiException.badRequest("Only JPEG, PNG or WebP images are allowed");
        try {
            byte[] head = new byte[12];
            int read;
            try (InputStream in = file.getInputStream()) {
                read = in.readNBytes(head, 0, head.length);
            }
            if (!matchesMagic(declared, head, read)) {
                throw ApiException.badRequest("The file content does not look like a valid " + ext.substring(1).toUpperCase() + " image");
            }
            String name = UUID.randomUUID() + ext;
            UploadedFile f = new UploadedFile();
            f.setName(name);
            f.setContentType(declared);
            f.setData(file.getBytes());
            f.setSizeBytes(f.getData().length);
            files.save(f);
            return new StoredFile(name, "/uploads/" + name, declared, file.getSize());
        } catch (IOException e) {
            throw new IllegalStateException("Could not store the uploaded file", e);
        }
    }

    /** A stored photo, from the database or (for older uploads) the local upload folder. */
    @Transactional(readOnly = true)
    public Optional<Photo> load(String name) {
        if (name == null || !NAME.matcher(name).matches()) return Optional.empty();
        Optional<Photo> fromDb = files.findById(name).map(f -> new Photo(f.getContentType(), f.getData()));
        if (fromDb.isPresent()) return fromDb;
        Path p = root.resolve(name).normalize();
        if (!p.startsWith(root) || !Files.isRegularFile(p)) return Optional.empty();
        try {
            String type = name.endsWith(".png") ? "image/png" : name.endsWith(".webp") ? "image/webp" : "image/jpeg";
            return Optional.of(new Photo(type, Files.readAllBytes(p)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public record Photo(String contentType, byte[] data) { }

    private static boolean matchesMagic(String type, byte[] b, int n) {
        return switch (type) {
            case "image/jpeg" -> n >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
            case "image/png" -> n >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
            case "image/webp" -> n >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
            default -> false;
        };
    }
}
