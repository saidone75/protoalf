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

package org.saidone.restless.sdk;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.codec.ErrorDecoder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.AllArgsConstructor;
import lombok.val;
import org.alfresco.core.handler.PeopleApiClient;
import org.alfresco.core.model.*;
import org.saidone.restless.api.PersonCompany;
import org.saidone.restless.api.PersonInfo;
import org.saidone.restless.client.PersonServiceClient;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

/** SDK adapter for reads of a single Alfresco person. */
@AllArgsConstructor
public final class GrpcPeopleApi implements PeopleApiClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final PersonServiceClient people;
    private final ErrorDecoder decoder;

    /**
     * Creates the SDK adapter with default Feign error mapping.
     *
     * @param people shared client supplying the repository caller's ticket
     */
    public GrpcPeopleApi(PersonServiceClient people) {
        this(people, null);
    }

    /**
     * Reads the native person profile and capabilities under the client ticket's identity.
     *
     * @param personId person ID or {@code -me-} for the current caller
     * @param fields optional flat response fields; null or empty selects the default profile
     * @return the person entry with HTTP 200
     */
    @Override public ResponseEntity<PersonEntry> getPerson(String personId, List<String> fields) {
        val operation = "PeopleApi#getPerson";
        if (personId == null || personId.isBlank())
            throw SdkErrors.invalid(operation);
        val selection = SdkNodeSelection.tokens(fields, operation);
        try {
            val person = toPerson(people.getPerson(personId), selection);
            return ResponseEntity.ok(new PersonEntry().entry(person));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    private static Person toPerson(PersonInfo info, Set<String> fields) {
        val person = new Person();
        if (info.hasId() && selected(fields, "id"))
            person.setId(info.getId());
        if (info.hasFirstName() && selected(fields, "firstName"))
            person.setFirstName(info.getFirstName());
        if (info.hasLastName() && selected(fields, "lastName"))
            person.setLastName(info.getLastName());
        if (info.hasDisplayName() && selected(fields, "displayName"))
            person.setDisplayName(info.getDisplayName());
        if (info.hasDescription() && selected(fields, "description"))
            person.setDescription(info.getDescription());
        if (info.hasAvatarId() && selected(fields, "avatarId"))
            person.setAvatarId(info.getAvatarId());
        if (info.hasEmail() && selected(fields, "email"))
            person.setEmail(info.getEmail());
        if (info.hasSkypeId() && selected(fields, "skypeId"))
            person.setSkypeId(info.getSkypeId());
        if (info.hasGoogleId() && selected(fields, "googleId"))
            person.setGoogleId(info.getGoogleId());
        if (info.hasInstantMessageId() && selected(fields, "instantMessageId"))
            person.setInstantMessageId(info.getInstantMessageId());
        if (info.hasJobTitle() && selected(fields, "jobTitle"))
            person.setJobTitle(info.getJobTitle());
        if (info.hasLocation() && selected(fields, "location"))
            person.setLocation(info.getLocation());
        if (info.hasMobile() && selected(fields, "mobile"))
            person.setMobile(info.getMobile());
        if (info.hasTelephone() && selected(fields, "telephone"))
            person.setTelephone(info.getTelephone());
        if (info.hasUserStatus() && selected(fields, "userStatus"))
            person.setUserStatus(info.getUserStatus());
        if (info.hasEnabled() && selected(fields, "enabled"))
            person.setEnabled(info.getEnabled());
        if (info.hasEmailNotificationsEnabled() && selected(fields, "emailNotificationsEnabled"))
            person.setEmailNotificationsEnabled(info.getEmailNotificationsEnabled());
        if (info.hasStatusUpdatedAtMs() && selected(fields, "statusUpdatedAt"))
            person.setStatusUpdatedAt(Instant.ofEpochMilli(info.getStatusUpdatedAtMs()).atOffset(ZoneOffset.UTC));
        if (info.getAspectNamesCount() > 0 && selected(fields, "aspectNames"))
            person.setAspectNames(info.getAspectNamesList());
        if (info.hasPropertiesJson() && selected(fields, "properties")) {
            try {
                person.setProperties(JSON.readValue(info.getPropertiesJson(), Object.class));
            } catch (JsonProcessingException e) {
                throw Status.INTERNAL.withCause(e).asRuntimeException();
            }
        }
        if (info.hasCompany() && selected(fields, "company"))
            person.setCompany(toCompany(info.getCompany()));
        if (info.hasCapabilities() && selected(fields, "capabilities")) {
            val input = info.getCapabilities();
            val capabilities = new Capabilities();
            if (input.hasIsAdmin())
                capabilities.setIsAdmin(input.getIsAdmin());
            if (input.hasIsGuest())
                capabilities.setIsGuest(input.getIsGuest());
            if (input.hasIsMutable())
                capabilities.setIsMutable(input.getIsMutable());
            person.setCapabilities(capabilities);
        }
        return person;
    }

    private static Company toCompany(PersonCompany info) {
        val company = new Company();
        if (info.hasOrganization())
            company.setOrganization(info.getOrganization());
        if (info.hasAddress1())
            company.setAddress1(info.getAddress1());
        if (info.hasAddress2())
            company.setAddress2(info.getAddress2());
        if (info.hasAddress3())
            company.setAddress3(info.getAddress3());
        if (info.hasPostcode())
            company.setPostcode(info.getPostcode());
        if (info.hasTelephone())
            company.setTelephone(info.getTelephone());
        if (info.hasFax())
            company.setFax(info.getFax());
        if (info.hasEmail())
            company.setEmail(info.getEmail());
        return company;
    }

    private static boolean selected(Set<String> fields, String name) {
        return fields.isEmpty() || fields.contains(name);
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<PersonEntry> createPerson(PersonBodyCreate body, List<String> fields) {
        throw SdkErrors.notImplemented("PeopleApi#createPerson");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deauthorizeUser(String personId) {
        throw SdkErrors.notImplemented("PeopleApi#deauthorizeUser");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteAvatarImage(String personId) {
        throw SdkErrors.notImplemented("PeopleApi#deleteAvatarImage");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Resource> getAvatarImage(String personId, Boolean attachment, OffsetDateTime ifModifiedSince, Boolean placeholder) {
        throw SdkErrors.notImplemented("PeopleApi#getAvatarImage");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<PersonPaging> listPeople(Integer skipCount, Integer maxItems, List<String> orderBy, List<String> include, List<String> fields) {
        throw SdkErrors.notImplemented("PeopleApi#listPeople");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<AuthCodeEntry> reauthorizationCode(String personId) {
        throw SdkErrors.notImplemented("PeopleApi#reauthorizationCode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> reauthorizeUser(String personId, AuthKey key) {
        throw SdkErrors.notImplemented("PeopleApi#reauthorizeUser");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> requestPasswordReset(String personId, ClientBody body) {
        throw SdkErrors.notImplemented("PeopleApi#requestPasswordReset");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> resetPassword(String personId, PasswordResetBody body) {
        throw SdkErrors.notImplemented("PeopleApi#resetPassword");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> updateAvatarImage(String personId, byte[] content) {
        throw SdkErrors.notImplemented("PeopleApi#updateAvatarImage");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<PersonEntry> updatePerson(String personId, PersonBodyUpdate body, List<String> fields) {
        throw SdkErrors.notImplemented("PeopleApi#updatePerson");
    }
}
