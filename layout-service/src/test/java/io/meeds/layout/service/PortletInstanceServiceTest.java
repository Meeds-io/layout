/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service;

import static io.meeds.layout.service.PortletInstanceService.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import io.meeds.layout.model.PortletInstanceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstanceCategory;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.plugin.PortletInstancePreferencePlugin;
import io.meeds.layout.plugin.attachment.PortletInstanceAttachmentPlugin;
import io.meeds.layout.plugin.translation.PortletInstanceCategoryTranslationPlugin;
import io.meeds.layout.plugin.translation.PortletInstanceTranslationPlugin;
import io.meeds.layout.storage.PortletInstanceCategoryStorage;
import io.meeds.layout.storage.PortletInstanceLayoutStorage;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.social.translation.model.TranslationField;
import io.meeds.social.translation.service.TranslationService;

import lombok.SneakyThrows;

@SpringBootTest(classes = { PortletInstanceService.class, })
@ExtendWith(MockitoExtension.class)
public class PortletInstanceServiceTest {

  private static final String             DESCRIPTION = "testDescription";

  private static final String             TITLE       = "testTitle";

  private static final String             CONTENT_ID  = "test/portlet";

  private static final String             USERNAME    = "test";

  private static final String             INST_PERM   = "member:/platform/instanceMembers";

  private static final String             WINDOW_PERM = "member:/platform/windowMembers";

  @MockitoBean
  private LayoutAclService                layoutAclService;

  @MockitoBean
  private LayoutService                   layoutService;

  @MockitoBean
  private TranslationService              translationService;

  @MockitoBean
  private AttachmentService               attachmentService;

  @MockitoBean
  private LocaleConfigService             localeConfigService;

  @MockitoBean
  private PortletInstanceCategoryStorage  portletInstanceCategoryStorage;

  @MockitoBean
  private PortletInstanceLayoutStorage    portletInstanceLayoutStorage;

  @MockitoBean
  private PortletInstanceStorage          portletInstanceStorage;

  @MockitoBean
  private PortletService                  portletService;

  @MockitoBean
  private ListenerService                 listenerService;

  @Mock
  private PortletInstanceCategory         portletInstanceCategory;

  @Mock
  private PortletInstance                 portletInstance;

  @Mock
  private Application                     application;

  @Mock
  private LocaleConfig                    defaultLocaleConfig;

  @Mock
  private LocaleConfig                    localeConfig;

  @Mock
  private PortletInstancePreferencePlugin plugin;

  @Autowired
  private PortletInstanceService          portletInstanceService;

  private String                          testuser    = "testuser";

  @Test
  public void getPortletInstances() {
    when(portletInstance.getId()).thenReturn(2l);
    when(portletInstance.getContentId()).thenReturn(CONTENT_ID);

    when(portletInstanceStorage.getPortletInstances()).thenReturn(Collections.singletonList(portletInstance));
    List<PortletInstance> portletInstances = portletInstanceService.getPortletInstances();
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(portletInstance.getId(), portletInstances.get(0).getId());
    assertEquals(portletInstance.getContentId(), portletInstances.get(0).getContentId());
    assertNull(portletInstances.get(0).getName());
    assertNull(portletInstances.get(0).getDescription());
    assertEquals(0l, portletInstances.get(0).getIllustrationId());
  }

  @Test
  public void getPortletInstancesByCategoryId() {
    when(portletInstance.getId()).thenReturn(2l);
    when(portletInstance.getContentId()).thenReturn(CONTENT_ID);

    when(portletInstanceStorage.getPortletInstances(3l)).thenReturn(Collections.singletonList(portletInstance));
    List<PortletInstance> portletInstances = portletInstanceService.getPortletInstances(3l, null, null, false);
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(portletInstance.getId(), portletInstances.get(0).getId());
    assertEquals(portletInstance.getContentId(), portletInstances.get(0).getContentId());
    assertNull(portletInstances.get(0).getName());
    assertNull(portletInstances.get(0).getDescription());
    assertEquals(0l, portletInstances.get(0).getIllustrationId());
  }

  @Test
  public void getPortletInstancesWithExpand() throws ObjectNotFoundException {
    PortletInstance template = newPortletInstance();
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);

    when(portletInstanceStorage.getPortletInstances()).thenReturn(Collections.singletonList(template));

    List<PortletInstance> portletInstances = portletInstanceService.getPortletInstances();
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(template.getId(), portletInstances.get(0).getId());
    assertEquals(template.getContentId(), portletInstances.get(0).getContentId());
    assertEquals(template.getIllustrationId(), portletInstances.get(0).getIllustrationId());

    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.TITLE_FIELD_NAME)).thenThrow(ObjectNotFoundException.class);
    portletInstances = portletInstanceService.getPortletInstances();
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());

    reset(translationService);

    TranslationField titleTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.TITLE_FIELD_NAME)).thenReturn(titleTranslationField);
    portletInstances = portletInstanceService.getPortletInstances(0, null, Locale.ENGLISH, true);
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(template.getId(), portletInstances.get(0).getId());
    assertEquals(template.getContentId(), portletInstances.get(0).getContentId());
    assertNull(portletInstances.get(0).getName());
    assertNull(portletInstances.get(0).getDescription());
    assertEquals(template.getIllustrationId(), portletInstances.get(0).getIllustrationId());

    String frTitle = TITLE;
    when(titleTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.FRENCH, frTitle));

    portletInstances = portletInstanceService.getPortletInstances(0, null, Locale.FRENCH, true);
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(frTitle, portletInstances.get(0).getName());

    TranslationField descriptionTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.DESCRIPTION_FIELD_NAME)).thenReturn(descriptionTranslationField);
    String enDesc = DESCRIPTION;
    when(descriptionTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.ENGLISH, enDesc));

    portletInstances = portletInstanceService.getPortletInstances(0, null, Locale.ENGLISH, true);
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(enDesc, portletInstances.get(0).getDescription());

    when(attachmentService.getAttachmentFileIds(PortletInstanceAttachmentPlugin.OBJECT_TYPE,
                                                "2")).thenReturn(Collections.singletonList("32"));
    portletInstances = portletInstanceService.getPortletInstances(0, null, Locale.ENGLISH, true);
    assertNotNull(portletInstances);
    assertEquals(1, portletInstances.size());
    assertEquals(32l, portletInstances.get(0).getIllustrationId());
  }

  @Test
  public void getPortletInstanceWithExpand() throws ObjectNotFoundException, IllegalAccessException {
    PortletInstance template = newPortletInstance();
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);

    when(portletInstanceStorage.getPortletInstance(template.getId())).thenReturn(template);

    PortletInstance retrievedPortletInstance = portletInstanceService.getPortletInstance(template.getId());
    assertNotNull(retrievedPortletInstance);
    assertEquals(template.getId(), retrievedPortletInstance.getId());
    assertEquals(template.getContentId(), retrievedPortletInstance.getContentId());
    assertEquals(template.getIllustrationId(), retrievedPortletInstance.getIllustrationId());

    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.TITLE_FIELD_NAME)).thenThrow(ObjectNotFoundException.class);
    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l, null, Locale.FRENCH, true);
    assertNotNull(retrievedPortletInstance);

    reset(translationService);

    TranslationField titleTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.TITLE_FIELD_NAME)).thenReturn(titleTranslationField);
    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l, null, Locale.FRENCH, true);
    assertNotNull(retrievedPortletInstance);
    assertEquals(template.getId(), retrievedPortletInstance.getId());
    assertEquals(template.getContentId(), retrievedPortletInstance.getContentId());
    assertNull(retrievedPortletInstance.getName());
    assertNull(retrievedPortletInstance.getDescription());
    assertEquals(template.getIllustrationId(), retrievedPortletInstance.getIllustrationId());

    String frTitle = TITLE;
    when(titleTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.FRENCH, frTitle));

    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l, null, Locale.FRENCH, true);
    assertEquals(frTitle, retrievedPortletInstance.getName());

    TranslationField descriptionTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                                template.getId(),
                                                PortletInstanceTranslationPlugin.DESCRIPTION_FIELD_NAME)).thenReturn(descriptionTranslationField);
    String enDesc = DESCRIPTION;
    when(descriptionTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.ENGLISH, enDesc));

    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l, null, Locale.ENGLISH, true);
    assertNotNull(retrievedPortletInstance);
    assertEquals(enDesc, retrievedPortletInstance.getDescription());

    when(attachmentService.getAttachmentFileIds(PortletInstanceAttachmentPlugin.OBJECT_TYPE,
                                                "2")).thenReturn(Collections.singletonList("32"));
    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l, null, Locale.GERMAN, true);
    assertNotNull(retrievedPortletInstance);
    assertEquals(32l, retrievedPortletInstance.getIllustrationId());
  }

  @Test
  public void getPortletInstance() {
    when(portletInstanceStorage.getPortletInstance(2l)).thenReturn(portletInstance);
    PortletInstance retrievedPortletInstance = portletInstanceService.getPortletInstance(3l);
    assertNull(retrievedPortletInstance);

    retrievedPortletInstance = portletInstanceService.getPortletInstance(2l);
    assertNotNull(retrievedPortletInstance);
    assertEquals(portletInstance, retrievedPortletInstance);
  }

  @Test
  public void createPortletInstance() throws IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.createPortletInstance(portletInstance, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceStorage.createPortletInstance(any())).thenAnswer(invocation -> invocation.getArgument(0));
    portletInstanceService.createPortletInstance(portletInstance, testuser);
    verify(portletInstanceStorage, times(1)).createPortletInstance(portletInstance);
    verify(listenerService).broadcast(INSTANCE_CREATED_EVENT, testuser, portletInstance);
  }

  @Test
  public void deletePortletInstance() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstance(2l, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.deletePortletInstance(2l, testuser));

    when(portletInstanceStorage.getPortletInstance(2l)).thenReturn(portletInstance);
    when(portletInstance.isSystem()).thenReturn(true);
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstance(2l, testuser));

    when(portletInstance.isSystem()).thenReturn(false);
    portletInstanceService.deletePortletInstance(2l, testuser);

    verify(attachmentService, times(1)).deleteAttachments(PortletInstanceAttachmentPlugin.OBJECT_TYPE, "2");
    verify(translationService, times(1)).deleteTranslationLabels(PortletInstanceTranslationPlugin.OBJECT_TYPE, 2l);
    verify(portletInstanceStorage, times(1)).deletePortletInstance(2l);
    verify(listenerService).broadcast(INSTANCE_DELETED_EVENT, testuser, portletInstance);
  }

  @Test
  public void deletePortletInstanceWhenException() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstance(2l, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceStorage.getPortletInstance(2l)).thenReturn(portletInstance);
    doThrow(RuntimeException.class).when(attachmentService).deleteAttachments(anyString(), any());
    doThrow(ObjectNotFoundException.class).when(translationService).deleteTranslationLabels(anyString(), anyLong());
    portletInstanceService.deletePortletInstance(2l, testuser);
    verify(portletInstanceStorage, times(1)).deletePortletInstance(2l);
  }

  @Test
  public void updatePortletInstance() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.updatePortletInstance(portletInstance, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceStorage.updatePortletInstance(any())).thenAnswer(invocation -> invocation.getArgument(0));
    portletInstanceService.updatePortletInstance(portletInstance, testuser);
    verify(portletInstanceStorage, times(1)).updatePortletInstance(portletInstance);
    verify(listenerService).broadcast(INSTANCE_UPDATED_EVENT, testuser, portletInstance);
  }

  @Test
  public void getPortletInstanceCategories() {
    when(portletInstanceCategory.getId()).thenReturn(2l);
    when(portletInstanceCategory.getIcon()).thenReturn(CONTENT_ID);

    when(portletInstanceCategoryStorage.getPortletInstanceCategories()).thenReturn(Collections.singletonList(portletInstanceCategory));
    List<PortletInstanceCategory> portletInstanceCategories = portletInstanceService.getPortletInstanceCategories();
    assertNotNull(portletInstanceCategories);
    assertEquals(1, portletInstanceCategories.size());
    assertEquals(portletInstanceCategory.getId(), portletInstanceCategories.get(0).getId());
    assertEquals(portletInstanceCategory.getIcon(), portletInstanceCategories.get(0).getIcon());
    assertNull(portletInstanceCategories.get(0).getName());
  }

  @Test
  public void getPortletInstanceCategoriesWithExpand() throws ObjectNotFoundException {
    PortletInstanceCategory category = newPortletInstanceCategory();
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);

    when(portletInstanceCategoryStorage.getPortletInstanceCategories()).thenReturn(Collections.singletonList(category));

    List<PortletInstanceCategory> portletInstanceCategorys = portletInstanceService.getPortletInstanceCategories();
    assertNotNull(portletInstanceCategorys);
    assertEquals(1, portletInstanceCategorys.size());
    assertEquals(category.getId(), portletInstanceCategorys.get(0).getId());
    assertEquals(category.getIcon(), portletInstanceCategorys.get(0).getIcon());
    assertNull(portletInstanceCategorys.get(0).getName());

    when(translationService.getTranslationField(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE,
                                                category.getId(),
                                                PortletInstanceCategoryTranslationPlugin.TITLE_FIELD_NAME)).thenThrow(ObjectNotFoundException.class);
    portletInstanceCategorys = portletInstanceService.getPortletInstanceCategories(null, Locale.ENGLISH, true);
    assertNotNull(portletInstanceCategorys);
    assertEquals(1, portletInstanceCategorys.size());

    reset(translationService);

    TranslationField titleTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE,
                                                category.getId(),
                                                PortletInstanceCategoryTranslationPlugin.TITLE_FIELD_NAME)).thenReturn(titleTranslationField);
    portletInstanceCategorys = portletInstanceService.getPortletInstanceCategories(null, Locale.FRENCH, true);
    assertNotNull(portletInstanceCategorys);
    assertEquals(1, portletInstanceCategorys.size());
    assertEquals(category.getId(), portletInstanceCategorys.get(0).getId());
    assertEquals(category.getIcon(), portletInstanceCategorys.get(0).getIcon());
    assertNull(portletInstanceCategorys.get(0).getName());

    String frTitle = TITLE;
    when(titleTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.FRENCH, frTitle));

    portletInstanceCategorys = portletInstanceService.getPortletInstanceCategories(null, Locale.FRENCH, true);
    assertNotNull(portletInstanceCategorys);
    assertEquals(1, portletInstanceCategorys.size());
    assertEquals(frTitle, portletInstanceCategorys.get(0).getName());

    portletInstanceCategorys = portletInstanceService.getPortletInstanceCategories(null, Locale.ENGLISH, true);
    assertNotNull(portletInstanceCategorys);
    assertEquals(1, portletInstanceCategorys.size());
  }

  @Test
  public void getPortletInstanceCategoryWithExpand() throws ObjectNotFoundException, IllegalAccessException {
    PortletInstanceCategory category = newPortletInstanceCategory();
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);

    when(portletInstanceCategoryStorage.getPortletInstanceCategory(category.getId())).thenReturn(category);

    PortletInstanceCategory retrievedPortletInstanceCategory =
                                                             portletInstanceService.getPortletInstanceCategory(category.getId());
    assertNotNull(retrievedPortletInstanceCategory);
    assertEquals(category.getId(), retrievedPortletInstanceCategory.getId());
    assertEquals(category.getIcon(), retrievedPortletInstanceCategory.getIcon());

    when(translationService.getTranslationField(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE,
                                                category.getId(),
                                                PortletInstanceCategoryTranslationPlugin.TITLE_FIELD_NAME)).thenThrow(ObjectNotFoundException.class);
    retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(category.getId(),
                                                                                         null,
                                                                                         Locale.FRENCH,
                                                                                         true);
    assertNotNull(retrievedPortletInstanceCategory);

    reset(translationService);

    TranslationField titleTranslationField = mock(TranslationField.class);
    when(translationService.getTranslationField(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE,
                                                category.getId(),
                                                PortletInstanceCategoryTranslationPlugin.TITLE_FIELD_NAME)).thenReturn(titleTranslationField);
    retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(category.getId(),
                                                                                         null,
                                                                                         Locale.FRENCH,
                                                                                         true);
    assertNotNull(retrievedPortletInstanceCategory);
    assertEquals(category.getId(), retrievedPortletInstanceCategory.getId());
    assertEquals(category.getIcon(), retrievedPortletInstanceCategory.getIcon());
    assertNull(retrievedPortletInstanceCategory.getName());

    String frTitle = TITLE;
    when(titleTranslationField.getLabels()).thenReturn(Collections.singletonMap(Locale.FRENCH, frTitle));

    retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(category.getId(),
                                                                                         null,
                                                                                         Locale.FRENCH,
                                                                                         true);
    assertEquals(frTitle, retrievedPortletInstanceCategory.getName());

    retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(category.getId(),
                                                                                         null,
                                                                                         Locale.ENGLISH,
                                                                                         true);
    assertNotNull(retrievedPortletInstanceCategory);
  }

  @Test
  public void getPortletInstanceCategory() {
    when(portletInstanceCategoryStorage.getPortletInstanceCategory(2l)).thenReturn(portletInstanceCategory);
    PortletInstanceCategory retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(3l);
    assertNull(retrievedPortletInstanceCategory);

    retrievedPortletInstanceCategory = portletInstanceService.getPortletInstanceCategory(2l);
    assertNotNull(retrievedPortletInstanceCategory);
    assertEquals(portletInstanceCategory, retrievedPortletInstanceCategory);
  }

  @Test
  public void createPortletInstanceCategory() throws IllegalAccessException {
    assertThrows(IllegalAccessException.class,
                 () -> portletInstanceService.createPortletInstanceCategory(portletInstanceCategory, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceCategoryStorage.createPortletInstanceCategory(any())).thenAnswer(invocation -> invocation.getArgument(0));
    portletInstanceService.createPortletInstanceCategory(portletInstanceCategory, testuser);
    verify(portletInstanceCategoryStorage, times(1)).createPortletInstanceCategory(portletInstanceCategory);
    verify(listenerService).broadcast(CATEGORY_CREATED_EVENT, testuser, portletInstanceCategory);
  }

  @Test
  public void deletePortletInstanceCategory() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstanceCategory(2l, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.deletePortletInstanceCategory(2l, testuser));

    when(portletInstanceCategoryStorage.getPortletInstanceCategory(2l)).thenReturn(portletInstanceCategory);
    when(portletInstanceCategory.isSystem()).thenReturn(true);
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstanceCategory(2l, testuser));

    when(portletInstanceCategory.isSystem()).thenReturn(false);
    portletInstanceService.deletePortletInstanceCategory(2l, testuser);

    verify(translationService, times(1)).deleteTranslationLabels(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE, 2l);
    verify(portletInstanceCategoryStorage, times(1)).deletePortletInstanceCategory(2l);
    verify(listenerService).broadcast(CATEGORY_DELETED_EVENT, testuser, portletInstanceCategory);
  }

  @Test
  public void deletePortletInstanceCategoryWhenException() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.deletePortletInstanceCategory(2l, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceCategoryStorage.getPortletInstanceCategory(2l)).thenReturn(portletInstanceCategory);
    doThrow(ObjectNotFoundException.class).when(translationService).deleteTranslationLabels(anyString(), anyLong());
    portletInstanceService.deletePortletInstanceCategory(2l, testuser);
    verify(portletInstanceCategoryStorage, times(1)).deletePortletInstanceCategory(2l);
  }

  @Test
  public void updatePortletInstanceCategory() throws ObjectNotFoundException, IllegalAccessException {
    assertThrows(IllegalAccessException.class,
                 () -> portletInstanceService.updatePortletInstanceCategory(portletInstanceCategory, testuser));

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    when(portletInstanceCategoryStorage.updatePortletInstanceCategory(any())).thenAnswer(invocation -> invocation.getArgument(0));
    portletInstanceService.updatePortletInstanceCategory(portletInstanceCategory, testuser);
    verify(portletInstanceCategoryStorage, times(1)).updatePortletInstanceCategory(portletInstanceCategory);
    verify(listenerService).broadcast(CATEGORY_UPDATED_EVENT, testuser, portletInstanceCategory);
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplication() {
    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME));
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(portletInstance, 0)).thenReturn(application);
    Application portletInstanceApplication = portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME);
    assertEquals(application, portletInstanceApplication);
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationNotFoundWhenWindowWasRemoved() {
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(null);
    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationPlaceholder() {
    assertNull(portletInstanceService.getPortletInstanceApplication(0, 0, USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstancePreferencesWhenNoPlugin() {
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(application.getStorageId()).thenReturn("3");
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID);

    Portlet portlet = new Portlet();
    portlet.setValue("test", "testValue");
    when(portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance)).thenReturn(application);
    when(portletInstanceLayoutStorage.getApplicationPreferences(Long.parseLong(application.getStorageId()))).thenReturn(portlet);

    List<PortletInstancePreference> portletInstancePreferences =
                                                               portletInstanceService.getPortletInstancePreferences(2,
                                                                                                                    new PortletInstanceContext(),
                                                                                                                    USERNAME);
    assertNotNull(portletInstancePreferences);
    assertEquals(1, portletInstancePreferences.size());
    assertEquals("test", portletInstancePreferences.get(0).getName());
    assertEquals("testValue", portletInstancePreferences.get(0).getValue());

    // without a portlet name, there is no plugin to ask
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(null);
    assertEquals(portletInstancePreferences,
                 portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstancePreferencesWithPlugin() {
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(application.getStorageId()).thenReturn("3");
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID.split("/")[1]);
    when(portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance)).thenReturn(application);
    when(plugin.getPortletName()).thenReturn(CONTENT_ID.split("/")[1]);
    portletInstanceService.addPortletInstancePreferencePlugin(plugin);
    try {
      when(plugin.generatePreferences(any(),
                                      any(),
                                      any())).thenReturn(Collections.singletonList(new PortletInstancePreference("test", "value")));

      List<PortletInstancePreference> portletInstancePreferences =
                                                                 portletInstanceService.getPortletInstancePreferences(2,
                                                                                                                      new PortletInstanceContext(),
                                                                                                                      USERNAME);
      assertNotNull(portletInstancePreferences);
      assertEquals(1, portletInstancePreferences.size());
      assertEquals("test", portletInstancePreferences.get(0).getName());
      assertEquals("value", portletInstancePreferences.get(0).getValue());
    } finally {
      portletInstanceService.removePortletInstancePreferencePlugin(plugin.getPortletName());
    }
  }

  /**
   * A plugin collected as a bean is asked nothing when it is named to the
   * service: its portlet name is read at the first lookup of a window's
   * preferences, and once.
   */
  @Test
  @SneakyThrows
  public void aCollectedPluginIsReadAtTheFirstLookup() {
    String portletName = "collectedPortlet";
    PortletInstancePreferencePlugin collectedPlugin = mock(PortletInstancePreferencePlugin.class);
    when(collectedPlugin.getPortletName()).thenReturn(portletName);
    when(collectedPlugin.generatePreferences(any(), any(), any())).thenReturn(List.of(new PortletInstancePreference("test",
                                                                                                                 "collectedValue")));
    AtomicInteger listings = new AtomicInteger();
    portletInstanceService.setCollectedPreferencePlugins(() -> {
      listings.incrementAndGet();
      return Map.of("collectedPluginBean", collectedPlugin);
    });
    try {
      verify(collectedPlugin, never()).getPortletName();
      assertEquals(0, listings.get());

      mockWindowOf(portletName);
      List<PortletInstancePreference> preferences = portletInstanceService.getPortletInstancePreferences(2,
                                                                                                        new PortletInstanceContext(),
                                                                                                        USERNAME);
      assertEquals(1, preferences.size());
      assertEquals("collectedValue", preferences.get(0).getValue());

      portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME);
      verify(collectedPlugin, times(1)).getPortletName();
      assertEquals(1, listings.get());
    } finally {
      portletInstanceService.setCollectedPreferencePlugins(null);
      portletInstanceService.removePortletInstancePreferencePlugin(portletName);
    }
  }

  /**
   * A plugin its add-on registered itself is kept when a collected plugin
   * names the same portlet.
   */
  @Test
  @SneakyThrows
  public void aSelfRegisteredPluginIsKeptOverACollectedOne() {
    String portletName = "sharedPortlet";
    when(plugin.getPortletName()).thenReturn(portletName);
    when(plugin.generatePreferences(any(), any(), any())).thenReturn(List.of(new PortletInstancePreference("test",
                                                                                                        "selfRegisteredValue")));
    portletInstanceService.addPortletInstancePreferencePlugin(plugin);
    PortletInstancePreferencePlugin collectedPlugin = mock(PortletInstancePreferencePlugin.class);
    when(collectedPlugin.getPortletName()).thenReturn(portletName);
    portletInstanceService.setCollectedPreferencePlugins(() -> Map.of("collectedPluginBean", collectedPlugin));
    try {
      mockWindowOf(portletName);
      List<PortletInstancePreference> preferences = portletInstanceService.getPortletInstancePreferences(2,
                                                                                                        new PortletInstanceContext(),
                                                                                                        USERNAME);
      assertEquals(1, preferences.size());
      assertEquals("selfRegisteredValue", preferences.get(0).getValue());
      verify(collectedPlugin, never()).generatePreferences(any(), any(), any());
    } finally {
      portletInstanceService.setCollectedPreferencePlugins(null);
      portletInstanceService.removePortletInstancePreferencePlugin(portletName);
    }
  }

  /**
   * A listing of the collected plugins that fails does not fail the lookup:
   * the window is exported as one of a portlet with no plugin, and the plugins
   * are listed again at the next lookup.
   */
  @Test
  @SneakyThrows
  public void aListingOfTheCollectedPluginsThatFailsIsMadeAgainAtTheNextLookup() {
    String portletName = "listedLaterPortlet";
    PortletInstancePreferencePlugin collectedPlugin = mock(PortletInstancePreferencePlugin.class);
    when(collectedPlugin.getPortletName()).thenReturn(portletName);
    when(collectedPlugin.generatePreferences(any(), any(), any())).thenReturn(Collections.emptyList());
    AtomicInteger listings = new AtomicInteger();
    portletInstanceService.setCollectedPreferencePlugins(() -> {
      if (listings.incrementAndGet() == 1) {
        throw new IllegalStateException("The plugins can't be listed yet");
      }
      return Map.of("collectedPluginBean", collectedPlugin);
    });
    try {
      mockWindowOf(portletName);
      List<PortletInstancePreference> preferences = portletInstanceService.getPortletInstancePreferences(2,
                                                                                                        new PortletInstanceContext(),
                                                                                                        USERNAME);
      assertEquals(1, preferences.size());
      assertEquals("name", preferences.get(0).getName());

      preferences = portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME);
      assertEquals(0, preferences.size());
      assertEquals(2, listings.get());
    } finally {
      portletInstanceService.setCollectedPreferencePlugins(null);
      portletInstanceService.removePortletInstancePreferencePlugin(portletName);
    }
  }

  /**
   * A collected plugin that cannot be created fails neither the lookup nor the
   * plugins read after it: its portlet's windows are exported with every
   * preference, as those of a portlet with no plugin, and it is read again at
   * the next lookup.
   */
  @Test
  @SneakyThrows
  public void aCollectedPluginThatCannotBeCreatedIsReadAgainAtTheNextLookup() {
    String brokenPortletName = "brokenPortlet";
    String otherPortletName = "otherPortlet";
    PortletInstancePreferencePlugin brokenPlugin = mock(PortletInstancePreferencePlugin.class);
    when(brokenPlugin.getPortletName()).thenThrow(new IllegalStateException("The plugin's bean can't be created"));
    PortletInstancePreferencePlugin otherPlugin = mock(PortletInstancePreferencePlugin.class);
    when(otherPlugin.getPortletName()).thenReturn(otherPortletName);
    when(otherPlugin.generatePreferences(any(), any(), any())).thenReturn(List.of(new PortletInstancePreference("test",
                                                                                                             "otherValue")));
    Map<String, PortletInstancePreferencePlugin> collectedPlugins = new LinkedHashMap<>();
    collectedPlugins.put("brokenPluginBean", brokenPlugin);
    collectedPlugins.put("otherPluginBean", otherPlugin);
    portletInstanceService.setCollectedPreferencePlugins(() -> collectedPlugins);
    try {
      mockWindowOf(otherPortletName);
      List<PortletInstancePreference> preferences = portletInstanceService.getPortletInstancePreferences(2,
                                                                                                        new PortletInstanceContext(),
                                                                                                        USERNAME);
      assertEquals(1, preferences.size());
      assertEquals("otherValue", preferences.get(0).getValue());

      mockWindowOf(brokenPortletName);
      preferences = portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME);
      assertEquals(1, preferences.size());
      assertEquals("name", preferences.get(0).getName());
      assertEquals("storedSettingName", preferences.get(0).getValue());

      doReturn(brokenPortletName).when(brokenPlugin).getPortletName();
      when(brokenPlugin.generatePreferences(any(), any(), any())).thenReturn(Collections.emptyList());
      preferences = portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME);
      assertEquals(0, preferences.size());
      verify(otherPlugin, times(1)).getPortletName();
    } finally {
      portletInstanceService.setCollectedPreferencePlugins(null);
      portletInstanceService.removePortletInstancePreferencePlugin(brokenPortletName);
      portletInstanceService.removePortletInstancePreferencePlugin(otherPortletName);
    }
  }

  @Test
  @SneakyThrows
  public void getPortletInstancePreferencesNeverReturnsAProtectedPreferenceButToADraft() {
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(application.getStorageId()).thenReturn("3");
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID.split("/")[1]);
    when(portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance)).thenReturn(application);
    when(portletService.getProtectedPreferences(CONTENT_ID.split("/")[1])).thenReturn(Set.of("groupIds"));
    Portlet portlet = new Portlet();
    portlet.setValue("pageSize", "12");
    portlet.setValue("groupIds", "[{\"groupId\":\"/spaces/hidden\"}]");
    when(portletInstanceLayoutStorage.getApplicationPreferences(3L)).thenReturn(portlet);

    // a viewer read, a copy, an export
    for (PortletInstanceContext context : java.util.Arrays.asList(new PortletInstanceContext(false, null),
                                                                  new PortletInstanceContext(true, new java.util.HashMap<>()),
                                                                  new PortletInstanceContext(false,
                                                                                             Map.of(PortletInstanceContext.DRAFT_PROPERTY,
                                                                                                    "false")))) {
      List<PortletInstancePreference> preferences = portletInstanceService.getPortletInstancePreferences(2, context, USERNAME);
      assertEquals(List.of("pageSize"), preferences.stream().map(PortletInstancePreference::getName).toList(), context.toString());
    }
    // a draft of the window, published back over it
    List<PortletInstancePreference> draft =
                                          portletInstanceService.getPortletInstancePreferences(2,
                                                                                               new PortletInstanceContext(false,
                                                                                                                          Map.of(PortletInstanceContext.DRAFT_PROPERTY,
                                                                                                                                 "true")),
                                                                                               USERNAME);
    assertEquals(Set.of("pageSize", "groupIds"), draft.stream().map(PortletInstancePreference::getName).collect(java.util.stream.Collectors.toSet()));
  }

  @Test
  public void exportApplicationPreferencesKeepsTheProtectedPreferencesOnACopyOnly() {
    when(application.getStorageId()).thenReturn("3");
    org.exoplatform.portal.config.model.ApplicationState state = org.mockito.Mockito.mock(org.exoplatform.portal.config.model.ApplicationState.class);
    when(application.getState()).thenReturn(state);
    when(layoutService.getId(state)).thenReturn(CONTENT_ID);
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID.split("/")[1]);
    when(portletService.getProtectedPreferences(CONTENT_ID.split("/")[1])).thenReturn(Set.of("groupIds"));
    Portlet portlet = new Portlet();
    portlet.setValue("pageSize", "12");
    portlet.setValue("groupIds", "[{\"groupId\":\"/platform/x\"}]");
    when(portletInstanceLayoutStorage.getApplicationPreferences(3L)).thenReturn(portlet);
    org.mockito.ArgumentCaptor<org.exoplatform.portal.config.model.ApplicationState> exported =
                                                                                             org.mockito.ArgumentCaptor.forClass(org.exoplatform.portal.config.model.ApplicationState.class);

    // a duplicated section keeps the window's groups
    portletInstanceService.exportApplicationPreferences(application, true);
    // a template does not
    portletInstanceService.exportApplicationPreferences(application);

    verify(application, org.mockito.Mockito.times(2)).setState(exported.capture());
    Portlet copy = ((org.exoplatform.portal.config.model.TransientApplicationState) exported.getAllValues().get(0)).getContentState();
    Portlet template = ((org.exoplatform.portal.config.model.TransientApplicationState) exported.getAllValues().get(1)).getContentState();
    assertEquals("[{\"groupId\":\"/platform/x\"}]", copy.getValue("groupIds"));
    assertEquals("12", copy.getValue("pageSize"));
    assertNull(template.getPreference("groupIds"));
    assertEquals("12", template.getValue("pageSize"));
  }

  /**
   * The People Directory's plugin and the protected-preference filter
   * together, with the protected set social declares: a duplicated site's
   * window, read with the copy marker, keeps its groups and its attribute
   * filter; a template or a page-API read gets the markers and none of the
   * protected preferences.
   */
  @Test
  public void peopleListWindowKeepsItsGroupsOnACopyAndGetsTheMarkerOtherwise() {
    io.meeds.layout.plugin.renderer.PeopleListPortletInstancePreferencePlugin peopleListPlugin =
                                                                                             new io.meeds.layout.plugin.renderer.PeopleListPortletInstancePreferencePlugin();
    portletInstanceService.addPortletInstancePreferencePlugin(peopleListPlugin);
    try {
      when(application.getStorageId()).thenReturn("3");
      org.exoplatform.portal.config.model.ApplicationState state = mock(org.exoplatform.portal.config.model.ApplicationState.class);
      when(application.getState()).thenReturn(state);
      when(layoutService.getId(state)).thenReturn("social/PeopleList");
      when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn("PeopleList");
      when(portletService.getProtectedPreferences("PeopleList")).thenReturn(Set.of("groupIds",
                                                                                   "guestsSpaceMembersOnly",
                                                                                   "attributeFilter"));
      Portlet portlet = new Portlet();
      portlet.setValue("pageSize", "12");
      portlet.setValue("groupIds", "[{\"groupId\":\"/spaces/hidden\",\"spaceId\":\"3\"}]");
      portlet.setValue("guestsSpaceMembersOnly", "false");
      portlet.setValue("attributeFilter", "{\"city\":[\"Tunis\"]}");
      when(portletInstanceLayoutStorage.getApplicationPreferences(3L)).thenReturn(portlet);

      Portlet copy = portletInstanceService.getApplicationPortletPreferences(application,
                                                                             new PortletInstanceContext(false,
                                                                                                        Map.of(PortletInstanceContext.COPY_PROPERTY,
                                                                                                               "true")));
      assertEquals("[{\"groupId\":\"/spaces/hidden\",\"spaceId\":\"3\"}]", copy.getValue("groupIds"));
      assertEquals("12", copy.getValue("pageSize"));
      assertEquals("false", copy.getValue("guestsSpaceMembersOnly"));
      assertEquals("{\"city\":[\"Tunis\"]}", copy.getValue("attributeFilter"));
      assertNull(copy.getPreference("groupsToSet"));
      assertNull(copy.getPreference("attributeFilterToSet"));

      Portlet template = portletInstanceService.getApplicationPortletPreferences(application);
      assertNull(template.getPreference("groupIds"));
      assertNull(template.getPreference("guestsSpaceMembersOnly"));
      assertNull(template.getPreference("attributeFilter"));
      assertEquals("true", template.getValue("groupsToSet"));
      assertEquals("true", template.getValue("attributeFilterToSet"));
      assertEquals("12", template.getValue("pageSize"));

      // the page API's read by application id passes no context
      org.mockito.ArgumentCaptor<org.exoplatform.portal.config.model.ApplicationState> read =
                                                                                         org.mockito.ArgumentCaptor.forClass(org.exoplatform.portal.config.model.ApplicationState.class);
      portletInstanceService.expandPortletPreferences(application, null);
      verify(application).setState(read.capture());
      Portlet viewer = ((org.exoplatform.portal.config.model.TransientApplicationState) read.getValue()).getContentState();
      assertNull(viewer.getPreference("groupIds"));
      assertNull(viewer.getPreference("attributeFilter"));
      assertEquals("true", viewer.getValue("groupsToSet"));
      assertEquals("true", viewer.getValue("attributeFilterToSet"));
    } finally {
      portletInstanceService.removePortletInstancePreferencePlugin(peopleListPlugin.getPortletName());
    }
  }

  @Test
  @SneakyThrows
  public void getPortletInstancePreferencesWhenNoPluginNoPreferences() {
    assertThrows(ObjectNotFoundException.class,
                 () -> portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME));

    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID.split("/")[1]);
    when(portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance)).thenReturn(application);
    when(application.getStorageId()).thenReturn("3");
    assertNotNull(portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME));
    assertEquals(0, portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME).size());
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationId() {
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(application);
    when(layoutAclService.hasAccessPermission(application, USERNAME)).thenReturn(true);

    Application portletInstanceApplication = portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME);
    assertEquals(application, portletInstanceApplication);
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationIdRefusedWhenNotAccessible() {
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(application);
    when(layoutAclService.hasAccessPermission(application, USERNAME)).thenReturn(false);

    assertThrows(IllegalAccessException.class, () -> portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationIdRefusedWhenPortletInstanceDoesNotAdmit() {
    PortletInstance restrictedInstance = newPortletInstance(INST_PERM);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(restrictedInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(application);

    assertThrows(IllegalAccessException.class, () -> portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME));
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationIdServedWhenOnlyPortletInstanceAdmits() {
    // The stored window predates the group the portlet instance now admits
    Application window = newWindow(WINDOW_PERM);
    PortletInstance instance = newPortletInstance(List.of(WINDOW_PERM, INST_PERM));
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(instance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(window);
    when(layoutAclService.hasAccessPermission(window, USERNAME)).thenReturn(false);
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);

    Application served = portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME);
    assertSame(window, served);
    assertArrayEquals(new String[] { WINDOW_PERM, INST_PERM }, served.getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByPortletInstanceIdAppliesPortletInstancePermissions() {
    // The stored window predates the group the portlet instance now admits
    Application window = newWindow(WINDOW_PERM);
    PortletInstance instance = newPortletInstance(List.of(WINDOW_PERM, INST_PERM));
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(instance);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(instance, 0)).thenReturn(window);
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);

    Application served = portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME);
    assertSame(window, served);
    assertArrayEquals(new String[] { WINDOW_PERM, INST_PERM }, served.getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationAppliesRemovedGroupAtOnce() {
    // The stored window still holds the group the portlet instance no longer admits
    PortletInstance instance = newPortletInstance(INST_PERM);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(instance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenAnswer(i -> newWindow(WINDOW_PERM, INST_PERM));
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(instance, 0)).thenAnswer(i -> newWindow(WINDOW_PERM, INST_PERM));
    when(layoutAclService.hasAccessPermission(any(ModelObject.class), anyString())).thenReturn(true);
    when(layoutAclService.hasPermission("removed", WINDOW_PERM)).thenReturn(true);
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);

    assertThrows(IllegalAccessException.class, () -> portletInstanceService.getPortletInstanceApplication(0, 3, "removed"));
    assertThrows(IllegalAccessException.class, () -> portletInstanceService.getPortletInstanceApplication(2, 0, "removed"));

    assertArrayEquals(new String[] { INST_PERM },
                      portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME).getAccessPermissions());
    assertArrayEquals(new String[] { INST_PERM },
                      portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME).getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationOfPortletInstanceWithoutPermissionsIsForEveryone() {
    PortletInstance instance = newPortletInstance(Collections.emptyList());
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(instance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenAnswer(i -> newWindow(WINDOW_PERM));
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(instance, 0)).thenAnswer(i -> newWindow(WINDOW_PERM));

    assertArrayEquals(new String[] { "Everyone" },
                      portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME).getAccessPermissions());
    assertArrayEquals(new String[] { "Everyone" },
                      portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME).getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationIdNotFoundWhenPortletInstanceWasDeleted() {
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(application);
    when(layoutAclService.hasAccessPermission(application, USERNAME)).thenReturn(true);

    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME));
    assertThrows(ObjectNotFoundException.class, () -> portletInstanceService.getPortletInstanceApplication(2, 0, USERNAME));
  }

  @Test
  @SneakyThrows
  public void getPortletInstanceApplicationByApplicationIdWithoutPortletInstanceChecksWindowOnly() {
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(0l);
    when(portletInstanceLayoutStorage.getPortletInstanceApplication(null, 3)).thenReturn(application);
    when(layoutAclService.hasAccessPermission(application, USERNAME)).thenReturn(true);

    assertEquals(application, portletInstanceService.getPortletInstanceApplication(0, 3, USERNAME));
    verify(portletInstanceStorage, never()).getPortletInstance(anyLong());
    verify(application, never()).setAccessPermissions(any());
  }

  @Test
  @SneakyThrows
  public void getApplicationPreferencesRefusedWhenPortletInstanceDoesNotAdmit() {
    PortletInstance restrictedInstance = newPortletInstance(INST_PERM);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(restrictedInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    mockWindowPreferences(true);

    assertThrows(IllegalAccessException.class,
                 () -> portletInstanceService.getApplicationPreferences(3, USERNAME, new PortletInstanceContext()));
    assertThrows(IllegalAccessException.class,
                 () -> portletInstanceService.getPortletInstancePreferences(2, new PortletInstanceContext(), USERNAME));
  }

  @Test
  @SneakyThrows
  public void getApplicationPreferencesServedWhenWindowAndPortletInstanceAdmit() {
    PortletInstance restrictedInstance = newPortletInstance(INST_PERM);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(restrictedInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);
    mockWindowPreferences(true);

    List<PortletInstancePreference> preferences =
                                                portletInstanceService.getApplicationPreferences(3,
                                                                                                 USERNAME,
                                                                                                 new PortletInstanceContext());
    assertEquals(1, preferences.size());
    assertEquals("test", preferences.get(0).getName());
    assertEquals("testValue", preferences.get(0).getValue());
  }

  @Test
  @SneakyThrows
  public void getApplicationPreferencesServedWhenOnlyPortletInstanceAdmits() {
    PortletInstance restrictedInstance = newPortletInstance(INST_PERM);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(restrictedInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);
    mockWindowPreferences(false);

    assertEquals(1, portletInstanceService.getApplicationPreferences(3, USERNAME, new PortletInstanceContext()).size());
  }

  @Test
  @SneakyThrows
  public void getApplicationPreferencesNotFoundWhenPortletInstanceWasDeleted() {
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    mockWindowPreferences(true);

    assertThrows(ObjectNotFoundException.class,
                 () -> portletInstanceService.getApplicationPreferences(3, USERNAME, new PortletInstanceContext()));
  }

  @Test
  @SneakyThrows
  public void getApplicationPreferencesWithoutPortletInstanceChecksWindowOnly() {
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(0l);
    mockWindowPreferences(true);

    assertEquals(1, portletInstanceService.getApplicationPreferences(3, USERNAME, new PortletInstanceContext()).size());
    verify(portletInstanceStorage, never()).getPortletInstance(anyLong());
  }

  @Test
  public void getAccessibleApplicationOwnedByPortletInstanceIsReadWithItsPermissions() {
    // The stored window predates the group the portlet instance now admits
    Application window = newWindow(WINDOW_PERM);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(newPortletInstance(List.of(WINDOW_PERM, INST_PERM)));
    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);
    when(layoutAclService.hasAccessPermission(window, USERNAME)).thenReturn(false);

    assertSame(window, portletInstanceService.getAccessibleApplication(window, USERNAME));
    assertArrayEquals(new String[] { WINDOW_PERM, INST_PERM }, window.getAccessPermissions());
    assertNull(portletInstanceService.getAccessibleApplication(newWindow(WINDOW_PERM), "other"));
    verify(portletInstanceStorage, times(2)).getPortletInstance(2);
  }

  @Test
  public void getAccessibleApplicationOwnedByPortletInstanceRefusesGroupItNoLongerAdmits() {
    Application window = newWindow(WINDOW_PERM, INST_PERM);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(newPortletInstance(INST_PERM));
    when(layoutAclService.hasPermission(USERNAME, WINDOW_PERM)).thenReturn(true);
    when(layoutAclService.hasAccessPermission(window, USERNAME)).thenReturn(true);

    assertNull(portletInstanceService.getAccessibleApplication(window, USERNAME));
  }

  @Test
  public void getAccessibleApplicationOfDeletedPortletInstanceIsRefused() {
    Application window = newWindow(WINDOW_PERM);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(2l);
    when(layoutAclService.hasAccessPermission(window, USERNAME)).thenReturn(true);

    assertNull(portletInstanceService.getAccessibleApplication(window, USERNAME));
  }

  @Test
  public void getAccessibleApplicationNoPortletInstanceOwnsIsReadWithItsOwnPermissions() {
    Application window = newWindow(WINDOW_PERM);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(3)).thenReturn(0l);
    when(layoutAclService.hasAccessPermission(window, USERNAME)).thenReturn(true);

    assertSame(window, portletInstanceService.getAccessibleApplication(window, USERNAME));
    assertNull(portletInstanceService.getAccessibleApplication(window, "other"));
    assertArrayEquals(new String[] { WINDOW_PERM }, window.getAccessPermissions());
    verify(portletInstanceStorage, never()).getPortletInstance(anyLong());
  }

  @Test
  public void getAccessibleApplicationWithoutNumericStorageIdSearchesNoPortletInstance() {
    Application withoutStorageId = new Application();
    withoutStorageId.setAccessPermissions(new String[] { WINDOW_PERM });
    Application withTransientStorageId = new Application("notNumeric");
    withTransientStorageId.setAccessPermissions(new String[] { WINDOW_PERM });
    Application withoutPositiveStorageId = new Application("0");
    withoutPositiveStorageId.setAccessPermissions(new String[] { WINDOW_PERM });
    when(layoutAclService.hasAccessPermission(withoutStorageId, USERNAME)).thenReturn(true);
    when(layoutAclService.hasAccessPermission(withTransientStorageId, USERNAME)).thenReturn(true);

    assertSame(withoutStorageId, portletInstanceService.getAccessibleApplication(withoutStorageId, USERNAME));
    assertSame(withTransientStorageId, portletInstanceService.getAccessibleApplication(withTransientStorageId, USERNAME));
    assertNull(portletInstanceService.getAccessibleApplication(withoutPositiveStorageId, USERNAME));
    verify(portletInstanceLayoutStorage, never()).getApplicationPortletInstanceId(anyLong());
    verify(portletInstanceStorage, never()).getPortletInstance(anyLong());
  }

  /**
   * Stubs the window 3 and what reading its preferences needs, so that a
   * request the service doesn't refuse is served.
   */
  private void mockWindowPreferences(boolean windowAdmitsUser) {
    when(portletInstanceLayoutStorage.getApplication(3)).thenReturn(application);
    lenient().when(application.getAccessPermissions()).thenReturn(new String[] { WINDOW_PERM });
    lenient().when(application.getStorageId()).thenReturn("3");
    when(layoutAclService.hasPermission(USERNAME, WINDOW_PERM)).thenReturn(windowAdmitsUser);
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(CONTENT_ID.split("/")[1]);
    Portlet portlet = new Portlet();
    portlet.setValue("test", "testValue");
    when(portletInstanceLayoutStorage.getApplicationPreferences(3)).thenReturn(portlet);
  }

  private PortletInstanceCategory newPortletInstanceCategory() {
    return new PortletInstanceCategory(3l, null, "icon", true, Collections.singletonList("Everyone"));
  }

  private PortletInstance newPortletInstance() {
    return newPortletInstance("Everyone");
  }

  private PortletInstance newPortletInstance(String permission) {
    return newPortletInstance(Collections.singletonList(permission));
  }

  @Test
  public void getPortletInstancesOfferedInNewslettersOnly() {
    PortletInstance offered = newPortletInstance(2l, true, Collections.emptyList());
    PortletInstance notOffered = newPortletInstance(3l, false, Collections.emptyList());
    PortletInstance notStated = newPortletInstance(4l, null, Collections.emptyList());
    when(portletInstanceStorage.getPortletInstances()).thenReturn(List.of(offered, notOffered, notStated));

    assertEquals(List.of(offered), portletInstanceService.getPortletInstances(0, true, USERNAME, null, false));
    assertEquals(List.of(offered, notOffered, notStated), portletInstanceService.getPortletInstances(0, false, USERNAME, null, false));
  }

  @Test
  public void getPortletInstancesOfferedInNewslettersKeepsThePermissionFilter() {
    PortletInstance offered = newPortletInstance(2l, true, List.of(INST_PERM));
    when(portletInstanceStorage.getPortletInstances()).thenReturn(List.of(offered));

    assertEquals(List.of(), portletInstanceService.getPortletInstances(0, true, USERNAME, null, false));

    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);
    assertEquals(List.of(offered), portletInstanceService.getPortletInstances(0, true, USERNAME, null, false));
  }

  /**
   * In newsletter mode a category is offered only while it holds an instance
   * offered in newsletters that the user may add to a page: neither a
   * category whose only such instance the user may not add, nor one whose
   * instances are not offered there, nor one the user may not open
   */
  @Test
  public void getPortletInstanceCategoriesHoldingAnInstanceOfferedInNewsletters() {
    PortletInstanceCategory withOffered = newCategory(11l, Collections.emptyList());
    PortletInstanceCategory withRefused = newCategory(12l, Collections.emptyList());
    PortletInstanceCategory withNotOffered = newCategory(13l, Collections.emptyList());
    PortletInstanceCategory empty = newCategory(14l, Collections.emptyList());
    PortletInstanceCategory closed = newCategory(15l, List.of(INST_PERM + "-category"));
    when(portletInstanceCategoryStorage.getPortletInstanceCategories()).thenReturn(List.of(withOffered,
                                                                                         withRefused,
                                                                                         withNotOffered,
                                                                                         empty,
                                                                                         closed));
    PortletInstance offered = newPortletInstance(2l, true, Collections.emptyList());
    offered.setCategoryId(11l);
    PortletInstance refused = newPortletInstance(3l, true, List.of(INST_PERM));
    refused.setCategoryId(12l);
    PortletInstance notOffered = newPortletInstance(4l, false, Collections.emptyList());
    notOffered.setCategoryId(13l);
    PortletInstance inClosedCategory = newPortletInstance(5l, true, Collections.emptyList());
    inClosedCategory.setCategoryId(15l);
    when(portletInstanceStorage.getPortletInstances()).thenReturn(List.of(offered, refused, notOffered, inClosedCategory));

    assertEquals(List.of(withOffered), portletInstanceService.getPortletInstanceCategories(true, USERNAME, null, false));
    assertEquals(List.of(withOffered, withRefused, withNotOffered, empty),
                 portletInstanceService.getPortletInstanceCategories(false, USERNAME, null, false));
    assertEquals(List.of(withOffered, withRefused, withNotOffered, empty),
                 portletInstanceService.getPortletInstanceCategories(USERNAME, null, false));

    when(layoutAclService.hasPermission(USERNAME, INST_PERM)).thenReturn(true);
    assertEquals(List.of(withOffered, withRefused), portletInstanceService.getPortletInstanceCategories(true, USERNAME, null, false));
  }

  private PortletInstanceCategory newCategory(long id, List<String> permissions) {
    PortletInstanceCategory category = new PortletInstanceCategory();
    category.setId(id);
    category.setPermissions(permissions);
    return category;
  }

  @Test
  public void updatePortletInstanceNotStatingNewsletterKeepsTheStoredValue() throws ObjectNotFoundException,
                                                                             IllegalAccessException {
    when(portletInstanceStorage.getPortletInstance(2l)).thenReturn(newPortletInstance(2l, true, Collections.emptyList()));
    when(portletInstanceStorage.updatePortletInstance(any())).thenAnswer(invocation -> invocation.getArgument(0));

    PortletInstance request = newPortletInstance(2l, null, Collections.emptyList());
    portletInstanceService.updatePortletInstance(request);
    assertEquals(Boolean.TRUE, request.getNewsletter());

    when(layoutAclService.isAdministrator(testuser)).thenReturn(true);
    PortletInstance restRequest = newPortletInstance(2l, null, Collections.emptyList());
    portletInstanceService.updatePortletInstance(restRequest, testuser);
    assertEquals(Boolean.TRUE, restRequest.getNewsletter());
    verify(portletInstanceStorage, times(2)).updatePortletInstance(any());
  }

  @Test
  public void updatePortletInstanceStatingNewsletterOffClearsIt() throws ObjectNotFoundException {
    when(portletInstanceStorage.updatePortletInstance(any())).thenAnswer(invocation -> invocation.getArgument(0));

    PortletInstance request = newPortletInstance(2l, false, Collections.emptyList());
    portletInstanceService.updatePortletInstance(request);

    assertEquals(Boolean.FALSE, request.getNewsletter());
    verify(portletInstanceStorage, never()).getPortletInstance(anyLong());
  }

  private PortletInstance newPortletInstance(long id, Boolean newsletter, List<String> permissions) {
    PortletInstance instance = newPortletInstance(permissions);
    instance.setId(id);
    instance.setNewsletter(newsletter);
    return instance;
  }

  private PortletInstance newPortletInstance(List<String> permissions) {
    return new PortletInstance(2l,
                               "name",
                               "description",
                               5l,
                               CONTENT_ID,
                               0,
                               Collections.singletonList(new PortletInstancePreference("prefName", "prefValue")),
                               7l,
                               permissions,
                               Collections.singletonList("edit"),
                               true,
                               false,
                               false,
                               false);
  }

  /**
   * A window read from the storage, whose stored access permissions are the
   * given ones.
   */
  private Application newWindow(String... storedAccessPermissions) {
    Application window = new Application("3");
    window.setAccessPermissions(storedAccessPermissions);
    return window;
  }

  private void mockWindowOf(String portletName) {
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(application.getStorageId()).thenReturn("3");
    when(portletInstanceLayoutStorage.getApplicationPortletName(application)).thenReturn(portletName);
    when(portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance)).thenReturn(application);
    Portlet portlet = new Portlet();
    portlet.setValue("name", "storedSettingName");
    lenient().when(portletInstanceLayoutStorage.getApplicationPreferences(3)).thenReturn(portlet);
  }

}
