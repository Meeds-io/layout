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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;
import org.exoplatform.commons.api.settings.data.Context;
import org.exoplatform.commons.api.settings.data.Scope;
import org.exoplatform.container.configuration.ConfigurationManager;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.PageTemplate;
import io.meeds.layout.model.PageTemplateDescriptor;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.PageTemplateService;

/**
 * The "newsletter" flag of a page template descriptor is applied once per
 * template, whatever the import version: a template the flag was never
 * applied to gets it, an administrator's switch-off stays, and a re-import or
 * a restore never writes the flag of a template that exists. The settings the
 * import records are kept in memory, so a write is read back as the store
 * would.
 */
@ExtendWith(MockitoExtension.class)
class PageTemplateNewsletterImportTest {

  private static final String            DESCRIPTOR_ID    = "newsletter";

  private static final String            LAYOUT_PATH      = "classpath:/newsletter/page.xml";

  private static final String            IMPORT_SCOPE     = "PAGE_TEMPLATE_IMPORT";

  private static final String            NEWSLETTER_SCOPE = "PAGE_TEMPLATE_NEWSLETTER_IMPORT";

  @Mock
  private LayoutTranslationImportService layoutTranslationService;

  @Mock
  private LayoutAclService               layoutAclService;

  @Mock
  private AttachmentService              attachmentService;

  @Mock
  private PageTemplateService            pageTemplateService;

  @Mock
  private SettingService                 settingService;

  @Mock
  private ConfigurationManager           configurationManager;

  @Spy
  @InjectMocks
  private PageTemplateImportService      pageTemplateImportService;

  private final Map<String, String>      settings         = new HashMap<>();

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
  void testATemplateTheFlagWasNeverAppliedToGetsItOnceAndRecordsIt() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    when(pageTemplateService.getPageTemplate(5)).thenReturn(pageTemplate(5, false));

    pageTemplateImportService.importDescriptor(descriptor(true), false);

    ArgumentCaptor<PageTemplate> updated = ArgumentCaptor.forClass(PageTemplate.class);
    verify(pageTemplateService).updatePageTemplate(updated.capture());
    assertEquals(Boolean.TRUE, updated.getValue().getNewsletter());
    assertEquals("5", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
    verify(pageTemplateService, never()).createPageTemplate(any());
  }

  @Test
  void testAnAdministratorsSwitchOffStays() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");

    pageTemplateImportService.importDescriptor(descriptor(true), false);

    verify(pageTemplateService, never()).getPageTemplate(anyLong());
    verify(pageTemplateService, never()).updatePageTemplate(any());
  }

  @Test
  void testANewTemplateIsCreatedOffered() throws Exception {
    readsLayout();
    when(pageTemplateService.createPageTemplate(any())).thenAnswer(invocation -> {
      PageTemplate created = invocation.getArgument(0);
      created.setId(7);
      return created;
    });
    when(pageTemplateService.getPageTemplate(7)).thenReturn(pageTemplate(7, true));

    pageTemplateImportService.importDescriptor(descriptor(true), false);

    ArgumentCaptor<PageTemplate> created = ArgumentCaptor.forClass(PageTemplate.class);
    verify(pageTemplateService).createPageTemplate(created.capture());
    assertEquals(Boolean.TRUE, created.getValue().getNewsletter());
    assertEquals("7", settings.get(IMPORT_SCOPE + DESCRIPTOR_ID));
    assertEquals("7", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
    verify(pageTemplateService, never()).updatePageTemplate(any());
  }

  @Test
  void testAForcedReimportKeepsAnExistingTemplatesChoice() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");
    readsLayout();
    when(pageTemplateService.getPageTemplate(5)).thenReturn(pageTemplate(5, false));
    when(pageTemplateService.updatePageTemplate(any())).thenAnswer(invocation -> invocation.getArgument(0));

    pageTemplateImportService.importDescriptor(descriptor(true), true);

    ArgumentCaptor<PageTemplate> updated = ArgumentCaptor.forClass(PageTemplate.class);
    verify(pageTemplateService, times(1)).updatePageTemplate(updated.capture());
    assertEquals(Boolean.FALSE, updated.getValue().getNewsletter());
    verify(pageTemplateService, never()).createPageTemplate(any());
  }

  @Test
  void testATemplateCreatedAgainOnAForcedReimportIsOfferedAgain() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");
    readsLayout();
    // An administrator deleted the template: its recorded id resolves to none
    when(pageTemplateService.getPageTemplate(5)).thenReturn(null);
    when(pageTemplateService.createPageTemplate(any())).thenAnswer(invocation -> {
      PageTemplate created = invocation.getArgument(0);
      created.setId(9);
      return created;
    });
    when(pageTemplateService.getPageTemplate(9)).thenReturn(pageTemplate(9, true));

    pageTemplateImportService.importDescriptor(descriptor(true), true);

    ArgumentCaptor<PageTemplate> created = ArgumentCaptor.forClass(PageTemplate.class);
    verify(pageTemplateService).createPageTemplate(created.capture());
    assertEquals(Boolean.TRUE, created.getValue().getNewsletter());
    assertEquals("9", settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
  }

  @Test
  void testRestoringATemplateKeepsItsChoice() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");
    settings.put(NEWSLETTER_SCOPE + DESCRIPTOR_ID, "5");
    ReflectionTestUtils.setField(pageTemplateImportService, "pageTemplateDescriptors", List.of(descriptor(true)));
    when(configurationManager.getInputStream(LAYOUT_PATH)).thenReturn(new ByteArrayInputStream("<container />".getBytes(StandardCharsets.UTF_8)));
    doReturn(new Container()).when(pageTemplateImportService).fromXML(anyString());
    when(layoutAclService.isAdministrator("admin")).thenReturn(true);
    when(pageTemplateService.getPageTemplate(5)).thenReturn(pageTemplate(5, false));
    when(pageTemplateService.updatePageTemplate(any())).thenAnswer(invocation -> invocation.getArgument(0));

    pageTemplateImportService.restorePageTemplate(5, "admin");

    ArgumentCaptor<PageTemplate> updated = ArgumentCaptor.forClass(PageTemplate.class);
    verify(pageTemplateService, times(1)).updatePageTemplate(updated.capture());
    assertEquals(Boolean.FALSE, updated.getValue().getNewsletter());
    verify(pageTemplateService, never()).createPageTemplate(any());
  }

  @Test
  void testADescriptorWithoutTheFlagRecordsNothing() throws Exception {
    settings.put(IMPORT_SCOPE + DESCRIPTOR_ID, "5");

    pageTemplateImportService.importDescriptor(descriptor(false), false);

    verify(pageTemplateService, never()).getPageTemplate(anyLong());
    verify(pageTemplateService, never()).updatePageTemplate(any());
    assertNull(settings.get(NEWSLETTER_SCOPE + DESCRIPTOR_ID));
  }

  private void readsLayout() throws Exception {
    when(configurationManager.getInputStream(LAYOUT_PATH)).thenReturn(new ByteArrayInputStream("<container />".getBytes(StandardCharsets.UTF_8)));
    doReturn(new Container()).when(pageTemplateImportService).fromXML(anyString());
    doNothing().when(pageTemplateImportService).saveIllustration(anyLong(), any());
  }

  private String key(Scope scope, String name) {
    return scope.getId() + name;
  }

  private PageTemplateDescriptor descriptor(boolean newsletter) {
    PageTemplateDescriptor descriptor = new PageTemplateDescriptor();
    descriptor.setId(DESCRIPTOR_ID);
    descriptor.setCategory("newsletter");
    descriptor.setSystem(true);
    descriptor.setLayoutPath(LAYOUT_PATH);
    descriptor.setNewsletter(newsletter);
    return descriptor;
  }

  private PageTemplate pageTemplate(long id, boolean newsletter) {
    PageTemplate pageTemplate = new PageTemplate(id, false, true, "newsletter", "{}");
    pageTemplate.setNewsletter(newsletter);
    return pageTemplate;
  }

}
