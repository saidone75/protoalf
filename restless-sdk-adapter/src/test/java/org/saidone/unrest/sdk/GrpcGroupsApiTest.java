package org.saidone.unrest.sdk;

import feign.FeignException;
import lombok.val;
import org.alfresco.core.handler.GroupsApi;
import org.alfresco.core.handler.GroupsApiClient;
import org.junit.jupiter.api.Test;
import org.saidone.unrest.api.GroupInfo;
import org.saidone.unrest.api.GroupsByPersonRequest;
import org.saidone.unrest.api.GroupsByPersonResponse;
import org.saidone.unrest.client.GroupServiceClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrpcGroupsApiTest {

    @Test
    void springReplacesTheSdkClientForTheVaultMembershipPage() {
        val original = mock(GroupsApiClient.class);
        val groups = mock(GroupServiceClient.class);
        val request = GroupsByPersonRequest.newBuilder().setPersonId("reader").setSkipCount(100).setMaxItems(100).build();
        when(groups.getGroupsByPersonId(request)).thenReturn(GroupsByPersonResponse.newBuilder()
                .setSkipCount(100).setMaxItems(100).setHasMoreItems(true).setTotalItems(201)
                .addEntries(GroupInfo.newBuilder().setId("GROUP_readers").setIsRoot(false)).build());

        try (val context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("unrest.sdk.enabled", "true")));
            context.register(UnrestSdkAutoConfiguration.class);
            context.registerBean("sdkGroups", GroupsApiClient.class, () -> original);
            context.registerBean(GroupServiceClient.class, () -> groups);
            context.refresh();

            val api = context.getBean(GroupsApi.class);
            assertSame(api, context.getBean("sdkGroups", GroupsApiClient.class));
            val list = api.listGroupMembershipsForPerson("reader", 100, 100, null, null, null, null).getBody().getList();
            assertEquals("GROUP_readers", list.getEntries().get(0).getEntry().getId());
            assertEquals(Boolean.FALSE, list.getEntries().get(0).getEntry().isIsRoot());
            assertEquals(1L, list.getPagination().getCount());
            assertEquals(100L, list.getPagination().getSkipCount());
            assertEquals(201L, list.getPagination().getTotalItems());
            assertEquals(Boolean.TRUE, list.getPagination().isHasMoreItems());
            assertEquals(501, assertThrows(FeignException.class, () -> api.getGroup("GROUP_readers", null, null)).status());
            verifyNoInteractions(original);
        }
    }
}
