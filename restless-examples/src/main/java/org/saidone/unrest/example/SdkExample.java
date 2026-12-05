package org.saidone.unrest.example;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.alfresco.core.handler.NodesApi;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** Uses original SDK signatures and DTOs; the enabled adapter routes both reads through gRPC. */
@Component
@Profile("sdk")
@AllArgsConstructor
@Slf4j
class SdkExample implements CommandLineRunner {

    private final NodesApi nodes;

    private final SdkExampleProperties settings;

    /**
     * Reads a node and its children through the SDK interfaces backed by gRPC.
     *
     * @param args parsed by Spring Boot for application configuration
     */
    @Override public void run(String... args) {
        val fields = List.of("id", "name");
        val node = nodes.getNode(settings.nodeRef(), null, null, fields).getBody().getEntry();
        log.info("SDK node: {} [{}]", node.getName(), node.getId());
        val page = nodes.listNodeChildren(node.getId(), 0, 10, List.of("name ASC"),
                null, null, null, false, fields).getBody().getList();
        log.info("SDK children: {} (total {})", page.getPagination().getCount(), page.getPagination().getTotalItems());
        for (val child : page.getEntries())
            log.info("  {} [{}]", child.getEntry().getName(), child.getEntry().getId());
    }
}
