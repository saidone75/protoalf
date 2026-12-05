/*
 * restless-alfresco - Alfresco repository services over gRPC
 * Copyright (C) 2026 Saidone
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License, version 3,
 * as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package org.saidone.restless.platform;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.rest.api.People;
import org.alfresco.rest.api.model.Person;
import org.alfresco.rest.framework.core.exceptions.EntityNotFoundException;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.security.NoSuchPersonException;
import org.saidone.restless.api.GetPersonRequest;
import org.saidone.restless.api.PersonCapabilities;
import org.saidone.restless.api.PersonCompany;
import org.saidone.restless.api.PersonInfo;
import org.saidone.restless.api.PersonServiceGrpc;

import java.util.function.Consumer;

/** Exposes Alfresco's native person representation in the authenticated caller's read transaction. */
public final class GrpcPersonService extends PersonServiceGrpc.PersonServiceImplBase {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final GrpcServiceSupport support;
    private final People people;

    /**
     * Creates the adapter for native person profiles and capabilities.
     *
     * @param services repository service registry for caller-scoped transactions
     * @param people native Alfresco person API
     */
    public GrpcPersonService(ServiceRegistry services, People people) {
        this.support = new GrpcServiceSupport(services);
        this.people = people;
    }

    /**
     * Resolves a person as the authenticated caller in a read-only transaction.
     *
     * @param request person ID or {@code -me-}
     * @param observer receives the profile or a mapped error, including {@code NOT_FOUND} for an unknown person
     */
    @Override public void getPerson(GetPersonRequest request, StreamObserver<PersonInfo> observer) {
        support.execute(observer, () -> getPerson(request.getPersonId()));
    }

    private PersonInfo getPerson(String personId) {
        if (personId.isBlank())
            throw Status.INVALID_ARGUMENT.withDescription("person_id is required").asRuntimeException();

        try {
            val person = people.getPerson(personId);
            if (person == null)
                throw Status.NOT_FOUND.asRuntimeException();
            return toInfo(person);
        } catch (EntityNotFoundException | NoSuchPersonException e) {
            throw Status.NOT_FOUND.asRuntimeException();
        }
    }

    private static PersonInfo toInfo(Person person) {
        val result = PersonInfo.newBuilder();
        set(person.getUserName(), result::setId);
        set(person.getFirstName(), result::setFirstName);
        set(person.getLastName(), result::setLastName);
        set(person.getDisplayName(), result::setDisplayName);
        set(person.getDescription(), result::setDescription);
        set(person.getAvatarId() == null ? null : person.getAvatarId().getId(), result::setAvatarId);
        set(person.getEmail(), result::setEmail);
        set(person.getSkypeId(), result::setSkypeId);
        set(person.getGoogleId(), result::setGoogleId);
        set(person.getInstantMessageId(), result::setInstantMessageId);
        set(person.getJobTitle(), result::setJobTitle);
        set(person.getLocation(), result::setLocation);
        set(person.getMobile(), result::setMobile);
        set(person.getTelephone(), result::setTelephone);
        set(person.getUserStatus(), result::setUserStatus);
        set(person.isEnabled(), result::setEnabled);
        set(person.isEmailNotificationsEnabled(), result::setEmailNotificationsEnabled);
        set(person.getStatusUpdatedAt(), date -> result.setStatusUpdatedAtMs(date.getTime()));
        set(person.getAspectNames(), result::addAllAspectNames);
        set(person.getCapabilities(), capabilities -> {
            val entry = PersonCapabilities.newBuilder();
            set(capabilities.get("isAdmin"), entry::setIsAdmin);
            set(capabilities.get("isGuest"), entry::setIsGuest);
            set(capabilities.get("isMutable"), entry::setIsMutable);
            result.setCapabilities(entry);
        });
        set(person.getCompany(), company -> {
            val entry = PersonCompany.newBuilder();
            set(company.getOrganization(), entry::setOrganization);
            set(company.getAddress1(), entry::setAddress1);
            set(company.getAddress2(), entry::setAddress2);
            set(company.getAddress3(), entry::setAddress3);
            set(company.getPostcode(), entry::setPostcode);
            set(company.getTelephone(), entry::setTelephone);
            set(company.getFax(), entry::setFax);
            set(company.getEmail(), entry::setEmail);
            result.setCompany(entry);
        });
        if (person.getProperties() != null) {
            try {
                result.setPropertiesJson(JSON.writeValueAsString(person.getProperties()));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Could not encode person properties", e);
            }
        }
        return result.build();
    }

    private static <T> void set(T value, Consumer<T> setter) {
        if (value != null)
            setter.accept(value);
    }
}
