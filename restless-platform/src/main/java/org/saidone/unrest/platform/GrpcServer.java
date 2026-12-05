package org.saidone.unrest.platform;

import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import lombok.Setter;
import org.alfresco.repo.node.archive.NodeArchiveService;
import org.alfresco.rest.api.Groups;
import org.alfresco.rest.api.People;
import org.alfresco.repo.rendition2.SynchronousTransformClient;
import org.alfresco.service.ServiceRegistry;

import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * Owns the lifecycle of the embedded Alfresco gRPC listener.
 *
 * <p>The module's Spring context invokes {@link #start} after repository services are available and {@link
 * #stop} during shutdown. One bounded worker pool serves all registered repository adapters. Each adapter uses
 * the same {@link TicketInterceptor}; only credential authentication bypasses the ticket check. Content
 * downloads use a separate bounded pool, with at most one active transfer per configured repository worker.
 *
 * <p>A certificate and private key enable server-side TLS. Plaintext listeners are restricted to loopback
 * addresses unless explicitly enabled for isolated benchmarks. Lifecycle methods are synchronized and repeated
 * start/stop calls are safe.
 */
@Slf4j
public final class GrpcServer {

    /**
     * Repository services used under the caller's transaction and authentication context.
     */
    private final ServiceRegistry services;

    /**
     * Optional synchronous transform client passed to the content service.
     */
    private final SynchronousTransformClient transforms;

    /**
     * Optional node archive service backing the trashcan adapter.
     */
    private final NodeArchiveService archive;

    /**
     * Whether start is allowed to create a listener.
     */
    private final boolean enabled;

    private final boolean allowInsecureRemote;

    /**
     * Bind hostname and TLS certificate/private-key paths; empty paths select plaintext.
     */
    private final String host, certificate, privateKey;

    /**
     * Listener port, worker count and maximum inbound gRPC message size in bytes.
     */
    private final int port, threads, maxMessageSize;

    /**
     * Active listener, or null when stopped or not yet started.
     */
    private Server server;

    private GrpcContentService contentService;

    /** Native Alfresco person lookup, supplied by the platform Spring context. */
    @Setter private People people;

    /** Native Alfresco group lookup, supplied by the platform Spring context. */
    @Setter private Groups groups;

    /** Per-upload retained payload threshold in bytes; zero selects disk staging immediately. */
    @Setter private long uploadMemoryThreshold = 1048576;

    /** Aggregate retained upload payload budget in bytes, excluding transport buffers and object overhead. */
    @Setter private long uploadMemoryLimit = 16777216;

    /** Aggregate temporary spool byte budget; content-store writes are accounted by Alfresco separately. */
    @Setter private long uploadTemporaryLimit = 8589934592L;

    /** Maximum admitted uploads, including those waiting for a repository transaction to commit. */
    @Setter private int uploadConcurrency = 8;

    /** Optional staging directory; blank uses the JVM temporary directory. */
    @Setter private String uploadTempDirectory = "";

    /**
     * Bounded worker pool owned by this listener and released during shutdown.
     */
    private ThreadPoolExecutor executor;

    /**
     * Creates a listener configuration; no network socket or worker pool is allocated until start is called.
     *
     * @param services Alfresco service registry; repository work uses its secured services
     * @param enabled whether the listener should start when requested
     * @param host bind hostname or IP address; plaintext requires a resolved loopback address
     * @param port TCP port in 1..65535
     * @param threads positive worker count for the bounded execution pool
     * @param maxMessageSize maximum inbound message size in bytes, at least 1024
     * @param certificate PEM certificate path, or blank for plaintext
     * @param privateKey PEM private-key path, or blank for plaintext
     */
    public GrpcServer(ServiceRegistry services, boolean enabled, String host, int port, int threads, int maxMessageSize, String certificate, String privateKey) {
        this(services, null, null, enabled, host, port, threads, maxMessageSize, certificate, privateKey);
    }

    /**
     * Creates a listener configuration; no network socket or worker pool is allocated until start is called.
     *
     * @param services Alfresco service registry; repository work uses its secured services
     * @param transforms synchronous text-transform client, or null to disable non-plain-text extraction
     * @param archive node archive service, or null to disable the trashcan service
     * @param enabled whether the listener should start when requested
     * @param host bind hostname or IP address; plaintext requires a resolved loopback address
     * @param port TCP port in 1..65535
     * @param threads positive worker count for the bounded execution pool
     * @param maxMessageSize maximum inbound message size in bytes, at least 1024
     * @param certificate PEM certificate path, or blank for plaintext
     * @param privateKey PEM private-key path, or blank for plaintext
     */
    public GrpcServer(ServiceRegistry services, SynchronousTransformClient transforms, NodeArchiveService archive, boolean enabled, String host, int port, int threads, int maxMessageSize, String certificate, String privateKey) {
        this(services, transforms, archive, enabled, host, port, threads, maxMessageSize, certificate, privateKey, false);
    }

    /**
     * Creates a listener with an explicit plaintext exception for isolated benchmark networks.
     *
     * @param services secured Alfresco services
     * @param transforms optional transform client
     * @param archive optional archive service
     * @param enabled whether to start the listener
     * @param host bind address
     * @param port listener port
     * @param threads repository worker count
     * @param maxMessageSize maximum inbound message bytes
     * @param certificate TLS certificate path, or blank
     * @param privateKey TLS private-key path, or blank
     * @param allowInsecureRemote explicitly allow remote plaintext for isolated benchmarks; default false
     */
    public GrpcServer(ServiceRegistry services, SynchronousTransformClient transforms, NodeArchiveService archive, boolean enabled, String host, int port, int threads, int maxMessageSize, String certificate, String privateKey, boolean allowInsecureRemote) {
        this.services = services;
        this.transforms = transforms;
        this.archive = archive;
        this.enabled = enabled;
        this.host = host;
        this.port = port;
        this.threads = threads;
        this.maxMessageSize = maxMessageSize;
        this.certificate = certificate;
        this.privateKey = privateKey;
        this.allowInsecureRemote = allowInsecureRemote;
    }

    /**
     * Starts the listener unless disabled or already running. Validates configuration, allocates a bounded
     * worker pool and registers every repository adapter with ticket interception.
     *
     * <p>TLS requires both a certificate and key. Without TLS, the resolved bind address must be loopback
     * unless the isolated-benchmark exception is explicitly enabled.
     * Startup failures after executor allocation shut down that executor before propagating the error.
     *
     * @throws IllegalArgumentException if listener limits or TLS settings are invalid, or plaintext binds
     *     outside loopback without the explicit exception
     * @throws Exception if address resolution, TLS setup or listener startup fails
     */
    public synchronized void start() throws Exception {
        if (!enabled || server != null)
            return;
        if (threads < 1 || port < 1 || port > 65535 || maxMessageSize < 1024)
            throw new IllegalArgumentException("Invalid gRPC configuration");
        val tls = !certificate.isBlank() && !privateKey.isBlank();
        if (certificate.isBlank() != privateKey.isBlank())
            throw new IllegalArgumentException("TLS requires certificate and key");
        if (!tls && !allowInsecureRemote && !InetAddress.getByName(host).isLoopbackAddress())
            throw new IllegalArgumentException("TLS is required for non-loopback gRPC listeners");
        executor = new ThreadPoolExecutor(threads, threads, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1024), new ThreadPoolExecutor.AbortPolicy());
        try {
            val uploads = new UploadStaging(uploadMemoryThreshold, uploadMemoryLimit, uploadTemporaryLimit, uploadConcurrency, uploadTempDirectory);
            contentService = new GrpcContentService(services, transforms, threads, uploads);
            val tickets = new TicketInterceptor(services.getAuthenticationService());
            val calls = new CallLoggingInterceptor();
            // Intercepted too: the interceptor lets Authenticate through and rejects anything else without a ticket.
            val builder = NettyServerBuilder.forAddress(new InetSocketAddress(host, port)).executor(executor).maxInboundMessageSize(maxMessageSize).maxConcurrentCallsPerConnection(100);
            val adapters = new ArrayList<BindableService>(List.of(new GrpcAuthenticationService(services.getAuthenticationService()), new GrpcNodeService(services), new GrpcFileFolderService(services), contentService, new GrpcVersionService(services), new GrpcSearchService(services), new GrpcDictionaryService(services)));
            if (people != null)
                adapters.add(new GrpcPersonService(services, people));
            if (groups != null)
                adapters.add(new GrpcGroupService(services, groups));
            if (archive != null)
                adapters.add(new GrpcNodeArchiveService(services, archive));
            for (val service : adapters) {
                // The last interceptor runs first: call logging wraps ticket validation, so rejected calls are logged too.
                builder.addService(ServerInterceptors.intercept(service, tickets, calls));
            }
            if (tls)
                builder.useTransportSecurity(new File(certificate), new File(privateKey));
            server = builder.build().start();
            log.info("Alfresco gRPC listening on {}:{} (TLS: {})", host, port, tls);
        } catch (Exception e) {
            if (contentService != null) {
                contentService.close();
                contentService = null;
            }
            executor.shutdownNow();
            executor = null;
            throw e;
        }
    }

    /**
     * Stops the listener and its worker pool. Allows up to ten seconds for graceful server termination, then
     * forces shutdown. Restores the interrupt flag if interrupted and clears lifecycle state so another start
     * is possible.
     */
    public synchronized void stop() {
        try {
            if (server != null && !server.shutdown().awaitTermination(10, TimeUnit.SECONDS))
                server.shutdownNow();
        } catch (InterruptedException e) {
            if (server != null)
                server.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            if (contentService != null) {
                contentService.close();
                contentService = null;
            }
            if (executor != null)
                executor.shutdownNow();
            server = null;
            executor = null;
        }
    }
}
