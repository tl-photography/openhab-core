/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.core.thing.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Map;
import java.util.Set;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openhab.core.common.SafeCaller;
import org.openhab.core.common.SafeCallerBuilder;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.events.EventPublisher;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.items.ItemStateConverter;
import org.openhab.core.items.events.ItemEventFactory;
import org.openhab.core.library.items.StringItem;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingRegistry;
import org.openhab.core.thing.binding.ThingHandler;
import org.openhab.core.thing.binding.builder.ChannelBuilder;
import org.openhab.core.thing.internal.profiles.SystemProfileFactory;
import org.openhab.core.thing.link.ItemChannelLink;
import org.openhab.core.thing.link.ItemChannelLinkRegistry;
import org.openhab.core.thing.profiles.Profile;
import org.openhab.core.thing.profiles.ProfileFactory;
import org.openhab.core.thing.profiles.ProfileTypeUID;

/**
 * Tests for the profile safe call cache of {@link CommunicationManager}.
 *
 * @author Thomas Leber - Initial contribution
 */
@NonNullByDefault
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class CommunicationManagerTest {

    private static final String ITEM_NAME = "item";
    private static final ProfileTypeUID PROFILE_TYPE_UID = new ProfileTypeUID("test", "profile");
    private static final ChannelUID CHANNEL_UID = new ChannelUID("binding:type:thing:channel");
    private static final ItemChannelLink LINK = new ItemChannelLink(ITEM_NAME, CHANNEL_UID,
            new Configuration(Map.of("profile", PROFILE_TYPE_UID.toString())));

    private @Mock @NonNullByDefault({}) SystemProfileFactory defaultProfileFactoryMock;
    private @Mock @NonNullByDefault({}) ItemChannelLinkRegistry itemChannelLinkRegistryMock;
    private @Mock @NonNullByDefault({}) ItemRegistry itemRegistryMock;
    private @Mock @NonNullByDefault({}) SafeCaller safeCallerMock;
    private @Mock @NonNullByDefault({}) SafeCallerBuilder<@NonNull Profile> safeCallerBuilderMock;
    private @Mock @NonNullByDefault({}) ThingRegistry thingRegistryMock;
    private @Mock @NonNullByDefault({}) Thing thingMock;
    private @Mock @NonNullByDefault({}) ProfileFactory profileFactoryMock;

    private @NonNullByDefault({}) CommunicationManager communicationManager;

    @BeforeEach
    public void setup() {
        when(itemRegistryMock.get(ITEM_NAME)).thenReturn(new StringItem(ITEM_NAME));
        when(itemChannelLinkRegistryMock.getLinks(ITEM_NAME)).thenReturn(Set.of(LINK));

        when(thingRegistryMock.get(CHANNEL_UID.getThingUID())).thenReturn(thingMock);
        when(thingMock.getChannel(CHANNEL_UID)).thenReturn(ChannelBuilder.create(CHANNEL_UID, "String").build());
        when(thingMock.getHandler()).thenReturn(mock(ThingHandler.class));

        when(profileFactoryMock.getSupportedProfileTypeUIDs()).thenReturn(Set.of(PROFILE_TYPE_UID));
        when(profileFactoryMock.createProfile(eq(PROFILE_TYPE_UID), any(), any()))
                .thenAnswer(invocation -> mock(Profile.class));

        when(safeCallerMock.create(any(Profile.class), eq(Profile.class))).thenReturn(safeCallerBuilderMock);
        when(safeCallerBuilderMock.withAsync()).thenReturn(safeCallerBuilderMock);
        when(safeCallerBuilderMock.withIdentifier(any())).thenReturn(safeCallerBuilderMock);
        when(safeCallerBuilderMock.withTimeout(anyLong())).thenReturn(safeCallerBuilderMock);
        when(safeCallerBuilderMock.build()).thenAnswer(invocation -> mock(Profile.class));

        communicationManager = new CommunicationManager(mock(AutoUpdateManager.class), defaultProfileFactoryMock,
                itemChannelLinkRegistryMock, itemRegistryMock, mock(ItemStateConverter.class),
                mock(EventPublisher.class), safeCallerMock, thingRegistryMock);
        communicationManager.addProfileFactory(profileFactoryMock);
    }

    @Test
    public void testLinkUpdateRemovesSafeCallProxy() {
        sendUpdate("a");
        assertThat(communicationManager.getProfileSafeCallCacheSize(), is(1));

        // a reloaded .items file reports every link as updated
        for (int i = 0; i < 5; i++) {
            communicationManager.updated(LINK, LINK);
            sendUpdate("b" + i);
        }

        assertThat(communicationManager.getProfileSafeCallCacheSize(), is(1));
    }

    @Test
    public void testLinkRemovalRemovesSafeCallProxy() {
        sendUpdate("a");
        communicationManager.removed(LINK);

        assertThat(communicationManager.getProfileSafeCallCacheSize(), is(0));
    }

    @Test
    public void testProfileFactoryRemovalRemovesSafeCallProxy() {
        sendUpdate("a");
        communicationManager.removeProfileFactory(profileFactoryMock);

        assertThat(communicationManager.getProfileSafeCallCacheSize(), is(0));
    }

    private void sendUpdate(String value) {
        communicationManager.receive(ItemEventFactory.createStateUpdatedEvent(ITEM_NAME, new StringType(value), null));
    }
}
