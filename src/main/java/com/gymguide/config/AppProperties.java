package com.gymguide.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String dataDir, Security security) {

    public record Security(String jwtSecret,
                           String encryptionKey,
                           boolean requireExplicitKeys,
                           long tokenTtlMinutes,
                           String corsOrigins) {

        public List<String> corsOriginList() {
            if (corsOrigins == null || corsOrigins.isBlank()) return List.of();
            return Arrays.stream(corsOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }
}
