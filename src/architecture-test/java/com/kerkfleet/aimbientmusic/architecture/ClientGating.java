package com.kerkfleet.aimbientmusic.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;

/**
 * Client-gated classes live in the {@code client} package or carry Dist.CLIENT
 * annotations. Dedicated servers must not load those classes.
 */
final class ClientGating {

    static final String CLIENT_PACKAGE = "com.kerkfleet.aimbientmusic.client";
    static final String MOD_CLASS = "com.kerkfleet.aimbientmusic.AImbientMusic";

    private ClientGating() {
    }

    static DescribedPredicate<JavaClass> clientGated() {
        return new DescribedPredicate<JavaClass>("client-gated") {
            @Override
            public boolean test(JavaClass input) {
                return isClientPackage(input) || hasClientDistAnnotation(input);
            }
        };
    }

    static DescribedPredicate<JavaClass> notClientGated() {
        return new DescribedPredicate<JavaClass>("not client-gated") {
            @Override
            public boolean test(JavaClass input) {
                return !isClientPackage(input) && !hasClientDistAnnotation(input);
            }
        };
    }

    static boolean isClientPackage(JavaClass input) {
        String pkg = input.getPackageName();
        return CLIENT_PACKAGE.equals(pkg) || pkg.startsWith(CLIENT_PACKAGE + ".");
    }

    static boolean hasClientDistAnnotation(JavaClass input) {
        if (annotationHasClientDist(input, "net.minecraftforge.api.distmarker.OnlyIn")) {
            return true;
        }
        return annotationHasClientDist(input, "net.minecraftforge.fml.common.Mod$EventBusSubscriber");
    }

    private static boolean annotationHasClientDist(JavaClass input, String annotationType) {
        if (!input.isAnnotatedWith(annotationType)) {
            return false;
        }
        JavaAnnotation<?> annotation = input.getAnnotationOfType(annotationType);
        Object value = annotation.get("value").orElse(null);
        return distIsClient(value);
    }

    private static boolean distIsClient(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Object[]) {
            Object[] values = (Object[]) value;
            for (Object entry : values) {
                if (distIsClient(entry)) {
                    return true;
                }
            }
            return false;
        }
        String rendered = String.valueOf(value);
        return "CLIENT".equals(rendered) || rendered.endsWith(".CLIENT");
    }
}
