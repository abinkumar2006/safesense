package com.safesense.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * An uploaded report photo, kept in PostgreSQL so it survives restarts and redeploys (hosts such as
 * Render's free plan wipe the local disk). Served at /uploads/{name}.
 */
@Entity
@Table(name = "uploaded_file")
@Getter
@Setter
@NoArgsConstructor
public class UploadedFile {

    /** File name, e.g. "3f2b...-....jpg" (UUID plus extension). */
    @Id
    @Column(length = 80)
    private String name;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    /** "bytea" in PostgreSQL; H2 (tests) accepts the same name. */
    @Column(name = "data", nullable = false, columnDefinition = "bytea")
    private byte[] data;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
