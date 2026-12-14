package com.lfae.api.config;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

import java.util.UUID;

/**
 * Tells GraalVM about classes used only through reflection, which the native image would leave
 * out. Only the native build reads it; on the normal JVM it changes nothing. A missing hint fails
 * at runtime with MissingReflectionRegistrationError, which names what to add here.
 */
@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeHints.Registrar.class)
public class NativeHints {

    static class Registrar implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            // Hibernate builds an array of each entity's id type when it starts (to load
            // several entities at once by id): UUID, Long and String are our id types.
            hints.reflection().registerType(UUID[].class);
            hints.reflection().registerType(Long[].class);
            hints.reflection().registerType(String[].class);

            // Spring's table for turning database error codes into exceptions (e.g. a duplicate
            // key); without it, it falls back to a rougher guess.
            hints.resources().registerPattern("org/springframework/jdbc/support/sql-error-codes.xml");
        }
    }
}
