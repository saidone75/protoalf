package org.saidone.protoalf.mcp;

import org.junit.jupiter.api.Test;
import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import lombok.val;
import org.saidone.protoalf.api.ContentServiceGrpc;
import org.saidone.protoalf.client.AlfrescoGrpcChannelPool;
import org.saidone.protoalf.client.AuthenticationServiceClient;
import org.saidone.protoalf.client.ContentServiceClient;
import org.saidone.protoalf.client.DictionaryServiceClient;
import org.saidone.protoalf.client.FileFolderServiceClient;
import org.saidone.protoalf.client.NodeArchiveServiceClient;
import org.saidone.protoalf.client.NodeServiceClient;
import org.saidone.protoalf.client.SearchServiceClient;
import org.saidone.protoalf.client.TicketProvider;
import org.saidone.protoalf.client.VersionServiceClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AlfrescoConfigurationTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AlfrescoProperties.class)
    @Import(AlfrescoConfiguration.class)
    static class TestConfiguration {
    }

    @Test
    void registersAllServiceClientsAndPreservesTheMcpToolContract() {
        new ApplicationContextRunner().withUserConfiguration(TestConfiguration.class).run(context -> {
            assertThat(context).hasNotFailed()
                    .hasSingleBean(AuthenticationServiceClient.class)
                    .hasSingleBean(AlfrescoGrpcChannelPool.class)
                    .hasSingleBean(TicketProvider.class)
                    .hasSingleBean(NodeServiceClient.class)
                    .hasSingleBean(NodeArchiveServiceClient.class)
                    .hasSingleBean(FileFolderServiceClient.class)
                    .hasSingleBean(ContentServiceClient.class)
                    .hasSingleBean(VersionServiceClient.class)
                    .hasSingleBean(SearchServiceClient.class)
                    .hasSingleBean(DictionaryServiceClient.class)
                    .hasSingleBean(NodeServiceTools.class)
                    .hasSingleBean(NodeArchiveServiceTools.class)
                    .hasSingleBean(FileFolderServiceTools.class)
                    .hasSingleBean(ContentServiceTools.class)
                    .hasSingleBean(SearchServiceTools.class)
                    .hasSingleBean(DictionaryServiceTools.class);
            assertThat(context.getBean(ToolCallbackProvider.class).getToolCallbacks())
                    .hasSize(15)
                    .extracting(callback -> callback.getToolDefinition().name())
                    .containsExactlyInAnyOrder(
                            "alfresco_get_node", "alfresco_update_node", "alfresco_delete_node",
                            "alfresco_list_trashcan", "alfresco_purge_trashcan_node", "alfresco_empty_trashcan",
                            "alfresco_list_children", "alfresco_create_folder", "alfresco_create_document",
                            "alfresco_move_node", "alfresco_copy_node",
                            "alfresco_read_content", "alfresco_update_content",
                            "alfresco_search", "alfresco_list_models");
            assertThat(context.getBean(AlfrescoGrpcChannelPool.class).size()).isEqualTo(1);
        });
    }

    @Test
    void configuredPoolSharesItsPrimaryChannelAndIsClosedWithTheContext() {
        val reference = new AtomicReference<AlfrescoGrpcChannelPool>();
        new ApplicationContextRunner().withUserConfiguration(TestConfiguration.class)
                .withPropertyValues("alfresco.grpc.content-channels=4").run(context -> {
                    assertThat(context).hasNotFailed();
                    val pool = context.getBean(AlfrescoGrpcChannelPool.class);
                    assertThat(pool.size()).isEqualTo(4);
                    assertThat(context.getBean(ManagedChannel.class)).isSameAs(pool.primary());
                    reference.set(pool);
                });
        assertThat(reference.get().primary().isShutdown()).isTrue();
        assertThatThrownBy(() -> reference.get().newCall(ContentServiceGrpc.getGetReaderMethod(), CallOptions.DEFAULT))
                .isInstanceOf(StatusRuntimeException.class).hasMessageContaining("UNAVAILABLE");
    }

    @Test
    void rejectsUnboundedOrEmptyPoolsDuringStartup() {
        for (val size : new int[] {0, 65}) {
            new ApplicationContextRunner().withUserConfiguration(TestConfiguration.class)
                    .withPropertyValues("alfresco.grpc.content-channels=" + size)
                    .run(context -> assertThat(context).hasFailed());
        }
    }
}
