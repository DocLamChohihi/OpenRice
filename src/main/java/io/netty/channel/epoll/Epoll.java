package io.netty.channel.epoll;

/**
 * Java 9+ guard for the bundled Netty 4.0.23 epoll transport.
 *
 * <p>Netty 4.0.x reaches into {@code java.nio.Buffer} internals to obtain the memory address of a
 * direct buffer. That stopped working in Java 9, so the native epoll reader throws
 * {@code "Unable to access address of buffer"} on every read. In Minecraft that shows up as
 * "Failed to connect to the server / Internal Exception: java.lang.RuntimeException: Unable to
 * access address of buffer". Netty fixed the direct-buffer access upstream (4.0.45), but this
 * project still links against the 4.0.23 library that the original 6.9.95 build shipped.
 *
 * <p>Minecraft only picks the epoll transport when {@link #isAvailable()} returns true; otherwise
 * it uses the NIO event loop and {@code NioSocketChannel}, which does not need direct-buffer
 * addresses and connects normally on Java 21. Returning {@code false} here keeps old Netty's
 * broken native transport out of the way while the rest of the client is unchanged.
 *
 * <p>This class shadows {@code io.netty.channel.epoll.Epoll} from {@code libs/libraries.jar}.
 * Compiled project classes come before the bundled libraries on the Gradle run task's classpath
 * and in the IDE module classpath, so this version wins at runtime.
 */
public final class Epoll {

    private static final Throwable UNAVAILABILITY_CAUSE = new UnsupportedOperationException(
            "The bundled Netty 4.0.23 epoll transport cannot access direct-buffer addresses on "
                    + "Java 9+; this client uses the NIO transport instead.");

    private Epoll() {
    }

    public static boolean isAvailable() {
        return false;
    }

    public static void ensureAvailability() {
        UnsatisfiedLinkError error = new UnsatisfiedLinkError(
                "failed to load the required native library: " + UNAVAILABILITY_CAUSE.getMessage());
        error.initCause(UNAVAILABILITY_CAUSE);
        throw error;
    }

    public static Throwable unavailabilityCause() {
        return UNAVAILABILITY_CAUSE;
    }
}
