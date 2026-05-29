package com.encodingvod.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FromPathRequest {
    @NotBlank(message = "Path is required")
    private String path;

    @NotBlank(message = "Title is required")
    private String title;

    private Integer priority = 0;
}
