package com.krikbuzz.dto;

import jakarta.validation.constraints.*;

public final class Requests {
    public record Signup(@NotBlank @Email @Size(max = 190) String email, @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 60) String name) {}
    public record Login(@NotBlank String email, @NotBlank String password) {}
    public record Predict(@NotNull @Min(1) @Max(2) Integer innings, @NotNull @Min(1) @Max(20) Integer over,
            @NotNull @Pattern(regexp = "0-5|6-10|11\\+") String bucket) {}
    public record Chat(@NotBlank @Size(max = 300) String text) {}
    public record Ask(@NotBlank @Size(max = 200) String question) {}
}
