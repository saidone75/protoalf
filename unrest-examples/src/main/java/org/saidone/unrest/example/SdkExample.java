package org.saidone.unrest.example;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.alfresco.core.handler.NodesApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** Uses original SDK signatures and DTOs; the enabled adapter routes both reads through gRPC. */
@Component
@Profile("sdk")
@RequiredArgsConstructor
@Slf4j
class SdkExample implements CommandLineRunner {

    private final NodesApi nodes;

    @Value("${example.node-ref:-root-}")
    private String nodeRef;

    @Override public void run(String... args) {
        val fields = List.of("id", "name");
        val node = nodes.getNode(nodeRef, null, null, fields).getBody().getEntry();
        log.info("SDK node: {} [{}]", node.getName(), node.getId());
        val page = nodes.listNodeChildren(node.getId(), 0, 10, List.of("name ASC"),
                null, null, null, false, fields).getBody().getList();
        log.info("SDK children: {} (total {})", page.getPagination().getCount(), page.getPagination().getTotalItems());
        for (val child : page.getEntries())
            log.info("  {} [{}]", child.getEntry().getName(), child.getEntry().getId());
    }
}
