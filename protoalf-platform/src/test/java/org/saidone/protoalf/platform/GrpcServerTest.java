package org.saidone.protoalf.platform;

import lombok.val;
import org.alfresco.service.ServiceRegistry;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class GrpcServerTest {

    @Test
    void explicitBenchmarkOverrideAllowsRemotePlaintext() throws Exception {
        int port;
        try (val socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        val server = new GrpcServer(mock(ServiceRegistry.class), null, null, true, "0.0.0.0", port, 2, 16777216, "", "", true);
        try {
            server.start();
            server.start();
        } finally {
            server.stop();
        }
    }

    @Test
    void rejectsRemoteCleartext() {
        val server = new GrpcServer(null, true, "0.0.0.0", 9090, 2, 16777216, "", "");
        assertThrows(IllegalArgumentException.class, server::start);
        server.stop();
    }

    @Test
    void rejectsPartialTlsConfiguration() {
        val server = new GrpcServer(null, true, "127.0.0.1", 9090, 2, 16777216, "cert.pem", "");
        assertThrows(IllegalArgumentException.class, server::start);
    }

    @Test
    void disabledServerDoesNotOpenSocket() throws Exception {
        val server = new GrpcServer(null, false, "127.0.0.1", 9090, 2, 16777216, "", "");
        server.start();
        server.stop();
    }
}
