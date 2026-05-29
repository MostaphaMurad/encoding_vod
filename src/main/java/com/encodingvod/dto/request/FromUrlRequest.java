package com.encodingvod.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FromUrlRequest {
    @NotBlank(message = "URL is required")
    private String url;

    @NotBlank(message = "Title is required")
    private String title;

    private Integer priority = 0;
}
