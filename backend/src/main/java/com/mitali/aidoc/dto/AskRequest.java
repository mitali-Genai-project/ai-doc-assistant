package com.mitali.aidoc.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AskRequest {

    @NotBlank(message = "Question must not be blank")
    private String question;

    @NotBlank(message = "Document ID must not be blank")
    private String docId;
}
