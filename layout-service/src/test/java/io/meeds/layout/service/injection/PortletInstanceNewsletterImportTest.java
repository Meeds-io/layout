/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package io.meeds.layout.service.injection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;
import org.exoplatform.commons.api.settings.data.Context;
import org.exoplatform.commons.api.settings.data.Scope;
import org.exoplatform.container.configuration.ConfigurationManager;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.PortletDescriptor;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstanceDescriptor;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.PortletInstanceService;
import io.meeds.layout.service.PortletService;

/**
 * The "newsletter" flag of a portlet instance descriptor is applied once per
 * instance, whatever the import version: an upgraded platform offers its
 * shipped instances, an administrator's switch-off stays, and a re-import
 * never writes the flag of an instance that exists. The settings the import
 * records are kept in memory, so a write is read back as the store would.
 */
@ExtendWith(MockitoExtension.class)
class PortletInstanceNewsletterImportTest {

  private static final String          DESCRIPTOR_ID     = "Image";

  private static final String          PORTLET_NAME      = "Image";

  private static final String          IMPORT_SCOPE      = "PORTLET_INSTANCE_IMPORT";

  private static final String          NEWSLETTER_SCOPE  = "PORTLET_INSTANCE_NEWSLETTER_IMPORT";

  @Mock
  private LayoutAclService             layoutAclService;

  @Mock
  private LayoutTranslationImportService layoutTranslationService;

  @Mock
  private AttachmentService            attachmentService;

  @Mock
  private PortletInstanceService       portletInstanceService;

  @Mock
  private PortletService               portletService;

  @Mock
  private SettingService               settingService;

  @Mock
  private ConfigurationManager         configurationManager;

  @InjectMocks
  private PortletInstanceImportService portletInstanceImportService;

  private final Map<String, String>    settings          = new HashMap<>();

  @BeforeEach
  void storeSettingsInMemory() {
    lenient().when(settingService.get(any(Context.class), any(Scope.class), anyString())).thenAnswer(invocation -> {
      String value = settings.get(key(invocation.getArgument(1), invocation.getArgument(2)));
      return value == null ? null : SettingValue.create(value);
    });
    lenient().doAnswer(invocation -> {
      SettingValue<?> value = invocation.getArgument(3);
      settings.put(key(invocation.getArgument(1), invocation.getArgument(2)), String.valueOf(value.getValue()));
      return null;
    }).when(settingService).set(any(Context.class), any(Scope.class), anyString(), any());
  }

  @Test
  void testUpgradeOffersAnImportedInstanceOnceAndRecordsIt() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    PortletInstance portletInstance = portletInstance(5, false);
    when(portletInstanceService.getPortletInstance(5)).thenReturn(portletInstance);

    portletInstanceImportService.importDescriptor(descriptor(true));

    ArgumentCaptor<PortletInstance> updated = ArgumentCaptor.forClass(PortletInstance.class);
    verify(portletInstanceService).updatePortletInstance(updated.capture());
    assertTrue(updated.getValue().getNewsletter());
    assertEquals("5", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
    verify(portletInstanceService, never()).createPortletInstance(any());
  }

  @Test
  void testAnAdministratorsSwitchOffStays() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");

    portletInstanceImportService.importDescriptor(descriptor(true));

    verify(portletInstanceService, never()).getPortletInstance(anyLong());
    verify(portletInstanceService, never()).updatePortletInstance(any());
  }

  @Test
  void testANewInstanceIsCreatedOffered() throws Exception {
    when(portletService.getPortlet(PORTLET_NAME)).thenReturn(portlet());
    when(portletInstanceService.createPortletInstance(any())).thenAnswer(invocation -> {
      PortletInstance created = invocation.getArgument(0);
      created.setId(7);
      return created;
    });
    when(portletInstanceService.getPortletInstance(7)).thenReturn(portletInstance(7, true));

    portletInstanceImportService.importDescriptor(descriptor(true));

    ArgumentCaptor<PortletInstance> created = ArgumentCaptor.forClass(PortletInstance.class);
    verify(portletInstanceService).createPortletInstance(created.capture());
    assertTrue(created.getValue().getNewsletter());
    assertEquals("7", settings.get(IMPORT_SCOPE + DESCRIPTOR_ID));
    assertEquals("7", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
    verify(portletInstanceService, never()).updatePortletInstance(any());
  }

  @Test
  void testAForcedReimportKeepsAnExistingInstancesChoice() throws Exception {
    ReflectionTestUtils.setField(portletInstanceImportService, "forceReimport", true);
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");
    when(portletService.getPortlet(PORTLET_NAME)).thenReturn(portlet());
    when(portletInstanceService.getPortletInstance(5)).thenReturn(portletInstance(5, false));
    when(portletInstanceService.updatePortletInstance(any())).thenAnswer(invocation -> invocation.getArgument(0));

    portletInstanceImportService.importDescriptor(descriptor(true));

    ArgumentCaptor<PortletInstance> updated = ArgumentCaptor.forClass(PortletInstance.class);
    verify(portletInstanceService, times(1)).updatePortletInstance(updated.capture());
    assertFalse(updated.getValue().getNewsletter());
    verify(portletInstanceService, never()).createPortletInstance(any());
  }

  @Test
  void testAnInstanceCreatedAgainOnAForcedReimportIsOfferedAgain() throws Exception {
    ReflectionTestUtils.setField(portletInstanceImportService, "forceReimport", true);
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");
    when(portletService.getPortlet(PORTLET_NAME)).thenReturn(portlet());
    // An administrator deleted the instance: its recorded id resolves to none
    when(portletInstanceService.getPortletInstance(5)).thenReturn(null);
    when(portletInstanceService.createPortletInstance(any())).thenAnswer(invocation -> {
      PortletInstance created = invocation.getArgument(0);
      created.setId(9);
      return created;
    });
    when(portletInstanceService.getPortletInstance(9)).thenReturn(portletInstance(9, true));

    portletInstanceImportService.importDescriptor(descriptor(true));

    ArgumentCaptor<PortletInstance> created = ArgumentCaptor.forClass(PortletInstance.class);
    verify(portletInstanceService).createPortletInstance(created.capture());
    assertTrue(created.getValue().getNewsletter());
    assertEquals("9", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
  }

  @Test
  void testADescriptorWithoutTheFlagRecordsNothing() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");

    portletInstanceImportService.importDescriptor(descriptor(false));

    verify(portletInstanceService, never()).getPortletInstance(anyLong());
    verify(portletInstanceService, never()).updatePortletInstance(any());
    assertNull(settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
  }

  @Test
  void testAPortletNotDeployedRecordsNothing() throws Exception {
    when(portletService.getPortlet(PORTLET_NAME)).thenReturn(null);

    portletInstanceImportService.importDescriptor(descriptor(true));

    verify(portletInstanceService, never()).createPortletInstance(any());
    verify(portletInstanceService, never()).getPortletInstance(anyLong());
    assertNull(settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
  }

  private String key(Scope scope, String name) {
    return scope.getId() + name;
  }

  private PortletInstanceDescriptor descriptor(boolean newsletter) {
    PortletInstanceDescriptor descriptor = new PortletInstanceDescriptor();
    descriptor.setNameId(DESCRIPTOR_ID);
    descriptor.setPortletName(PORTLET_NAME);
    descriptor.setCategoryNameId("content");
    descriptor.setNewsletter(newsletter);
    return descriptor;
  }

  private PortletDescriptor portlet() {
    PortletDescriptor portlet = new PortletDescriptor();
    portlet.setApplicationName("content");
    portlet.setPortletName(PORTLET_NAME);
    return portlet;
  }

  private PortletInstance portletInstance(long id, boolean newsletter) {
    PortletInstance portletInstance = new PortletInstance();
    portletInstance.setId(id);
    portletInstance.setContentId("content/" + PORTLET_NAME);
    portletInstance.setNewsletter(newsletter);
    return portletInstance;
  }

}
