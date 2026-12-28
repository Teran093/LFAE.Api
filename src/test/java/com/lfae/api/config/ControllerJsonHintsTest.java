package com.lfae.api.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.annotation.ReflectiveRuntimeHintsRegistrar;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The native image can only build and read the JSON types Spring registers for it while compiling.
 * Spring does that for @RequestBody, @RequestPart and the answers of every controller method; this
 * applies the same registration and checks that every record and every @JsonValue / @JsonCreator
 * reached from an endpoint is covered. It fails if a controller reads JSON some other way (e.g. a
 * String part parsed by hand), which the native image would only reveal in production.
 */
class ControllerJsonHintsTest {

    private static final String CONTROLLERS = "com.lfae.api.controllers";

    @Test
    void everyJsonTypeOfTheControllersIsRegistered() throws ClassNotFoundException {
        List<Class<?>> controllers = controllers();
        RuntimeHints hints = new RuntimeHints();
        new ReflectiveRuntimeHintsRegistrar().registerRuntimeHints(hints, controllers.toArray(Class<?>[]::new));

        Set<Class<?>> types = new HashSet<>();
        for (Class<?> controller : controllers) {
            for (Method method : controller.getDeclaredMethods()) {
                if (!isEndpoint(method)) {
                    continue;
                }
                for (Parameter parameter : method.getParameters()) {
                    if (parameter.isAnnotationPresent(RequestBody.class) || parameter.isAnnotationPresent(RequestPart.class)) {
                        collect(parameter.getParameterizedType(), types);
                    }
                }
                collect(method.getGenericReturnType(), types);
            }
        }

        List<String> missing = new ArrayList<>();
        for (Class<?> type : types) {
            if (type.isRecord()) {
                Constructor<?> constructor = canonicalConstructor(type);
                if (!RuntimeHintsPredicates.reflection().onConstructorInvocation(constructor).test(hints)) {
                    missing.add(type.getSimpleName() + " constructor");
                }
            }
            for (Method method : type.getDeclaredMethods()) {
                boolean jackson = method.isAnnotationPresent(JsonValue.class) || method.isAnnotationPresent(JsonCreator.class);
                if (jackson && !RuntimeHintsPredicates.reflection().onMethodInvocation(method).test(hints)) {
                    missing.add(type.getSimpleName() + "." + method.getName());
                }
            }
        }

        // Guards the test itself: the photo uploads' data parts and an enum must have been reached
        assertThat(types).extracting(Class::getSimpleName).contains("ImageUploadRequest", "CoverUploadRequest", "ImageKind");
        assertThat(missing).isEmpty();
    }

    private static List<Class<?>> controllers() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<Class<?>> controllers = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(CONTROLLERS)) {
            controllers.add(ClassUtils.forName(definition.getBeanClassName(), ControllerJsonHintsTest.class.getClassLoader()));
        }
        assertThat(controllers).isNotEmpty();
        return controllers;
    }

    // @GetMapping, @PostMapping... are all marked with @RequestMapping
    private static boolean isEndpoint(Method method) {
        return AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class);
    }

    /** Our own types reached from a JSON type: record components and generics (List<X>), recursively. */
    private static void collect(Type type, Set<Class<?>> types) {
        ResolvableType resolvable = ResolvableType.forType(type);
        for (ResolvableType generic : resolvable.getGenerics()) {
            collect(generic.getType(), types);
        }
        Class<?> clazz = resolvable.resolve();
        if (clazz == null || !clazz.getName().startsWith("com.lfae.api.") || !types.add(clazz)) {
            return;
        }
        if (clazz.isRecord()) {
            for (RecordComponent component : clazz.getRecordComponents()) {
                collect(component.getGenericType(), types);
            }
        }
    }

    private static Constructor<?> canonicalConstructor(Class<?> record) {
        Class<?>[] parameterTypes = new Class<?>[record.getRecordComponents().length];
        for (int i = 0; i < parameterTypes.length; i++) {
            parameterTypes[i] = record.getRecordComponents()[i].getType();
        }
        try {
            return record.getDeclaredConstructor(parameterTypes);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(record.getName() + " has no canonical constructor", e);
        }
    }
}
