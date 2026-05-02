package com.mitali.aidoc.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "documents")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String docId;          // UUID

    @Column(nullable = false)
    private String fileName;

    private Long fileSize;
    private String contentType;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status;  // PROCESSING | COMPLETED | FAILED

    private Integer chunkCount;
    private String errorMessage;

    private LocalDateTime uploadedAt;
    private LocalDateTime processedAt;
}
