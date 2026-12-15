package javax.lang.model;

/**
 * Minimal Android runtime compatibility shim for Eclipse ECJ 3.39.
 * ECJ's batch FileSystem initializer calls valueOf("RELEASE_12") to detect
 * modular-JDK support. Android has no javax.lang.model package, and this
 * check is not needed when compiling against android.jar.
 *
 * Keep this enum limited to constants; do not add JDK-only Runtime APIs.
 */
public enum SourceVersion {
    RELEASE_0, RELEASE_1, RELEASE_2, RELEASE_3, RELEASE_4, RELEASE_5,
    RELEASE_6, RELEASE_7, RELEASE_8, RELEASE_9, RELEASE_10, RELEASE_11,
    RELEASE_12, RELEASE_13, RELEASE_14, RELEASE_15, RELEASE_16, RELEASE_17,
    RELEASE_18, RELEASE_19, RELEASE_20, RELEASE_21, RELEASE_22, RELEASE_23,
    RELEASE_24, RELEASE_25
}
