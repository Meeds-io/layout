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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.ListenerService;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.PortletDescriptor;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.model.SectionTemplate;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.layout.storage.PortletStorage;
import io.meeds.layout.storage.SectionTemplateStorage;
import io.meeds.layout.util.JsonUtils;

/**
 * A portlet names, in its {@code layout-administrator-preferences} init-param,
 * the preferences only an administrator writes: from another user, the layout
 * saves keep a value that a section template or a portlet instance holds for
 * the same portlet, and the settings calls accept the stored value or null
 * alone. The page and site services run with their real portlet service.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdministratorPreferencesTest {

  private static final String     ADMIN         = "admin";

  private static final String     EDITOR        = "editor";

  private static final String     WIDGET        = "ide/WidgetPortlet";

  private static final String     OTHER         = "ide/OtherPortlet";

  private static final String     PLAIN         = "social/Plain";

  private static final String     DATA          = "data.init";

  private static final String     EXTRA         = "data.extra";

  private static final String     FROM_TEMPLATE = "value of the template";

  private static final String     FROM_INSTANCE = "value of the instance";

  private static final PageKey    PAGE_KEY      = PageKey.parse("portal::test::test");

  private static final SiteKey    SITE_KEY      = SiteKey.portal("test");

  @Mock
  private LayoutService           layoutService;

  @Mock
  private LayoutAclService        aclService;

  @Mock
  private ListenerService         listenerService;

  @Mock
  private PortletStorage          portletStorage;

  @Mock
  private SectionTemplateStorage  sectionTemplateStorage;

  @Mock
  private PortletInstanceStorage  portletInstanceStorage;

  private PageLayoutService       pageLayoutService;

  private SiteLayoutService       siteLayoutService;

  @BeforeEach
  void setUp() {
    PortletService portletService = new PortletService(portletStorage,
                                                       sectionTemplateStorage,
                                                       portletInstanceStorage,
                                                       aclService);
    pageLayoutService = new PageLayoutService();
    siteLayoutService = new SiteLayoutService();
    for (Object service : Arrays.asList(pageLayoutService, siteLayoutService)) {
      ReflectionTestUtils.setField(service, "layoutService", layoutService);
      ReflectionTestUtils.setField(service, "aclService", aclService);
      ReflectionTestUtils.setField(service, "listenerService", listenerService);
      ReflectionTestUtils.setField(service, "portletService", portletService);
    }
    for (String portlet : List.of("WidgetPortlet", "OtherPortlet")) {
      PortletDescriptor descriptor = new PortletDescriptor();
      descriptor.setAdministratorPreferences(List.of(DATA, EXTRA));
      when(portletStorage.getPortletDescriptor(portlet)).thenReturn(descriptor);
    }
    when(aclService.isAdministrator(ADMIN)).thenReturn(true);
    when(sectionTemplateStorage.getSectionTemplates()).thenReturn(List.of(template(1, ""),
                                                                         template(2, "not a content"),
                                                                         template(3, sectionContent(WIDGET, FROM_TEMPLATE))));
    PortletInstance instance = new PortletInstance();
    instance.setContentId(WIDGET);
    instance.setPreferences(List.of(new PortletInstancePreference(DATA, FROM_INSTANCE)));
    when(portletInstanceStorage.getPortletInstances()).thenReturn(List.of(instance));
  }

  @ParameterizedTest
  @CsvSource({ "page,false", "page,true", "site,false", "site,true" })
  void aLayoutSaveKeepsOnlyTheStoredValuesOfAnotherUser(String layout, boolean publish) throws Exception {
    Application changed = window(WIDGET, DATA, FROM_TEMPLATE + " ", "widgetId", "7");
    Application fromTemplate = window(WIDGET, DATA, FROM_TEMPLATE);
    Application fromInstance = window("/" + WIDGET, DATA, FROM_INSTANCE);
    Application otherPortlet = window(OTHER, DATA, FROM_TEMPLATE, "widgetId", "7");
    Application empty = window(WIDGET, DATA, null);
    Application undeclared = window(PLAIN, DATA, "any");
    Application oneEmpty = window(WIDGET, DATA, FROM_INSTANCE, EXTRA, null);
    Application otherName = window(WIDGET, EXTRA, FROM_TEMPLATE);

    save(layout,
         publish,
         EDITOR,
         changed,
         fromTemplate,
         fromInstance,
         otherPortlet,
         empty,
         undeclared,
         oneEmpty,
         otherName);

    assertNull(preferences(changed).getPreference(DATA));
    assertEquals("7", preferences(changed).getValue("widgetId"));
    assertEquals(FROM_TEMPLATE, preferences(fromTemplate).getValue(DATA));
    assertEquals(FROM_INSTANCE, preferences(fromInstance).getValue(DATA));
    assertNull(preferences(otherPortlet).getPreference(DATA));
    assertEquals("7", preferences(otherPortlet).getValue("widgetId"));
    assertNotNull(preferences(empty).getPreference(DATA));
    assertNull(preferences(empty).getValue(DATA));
    assertEquals("any", preferences(undeclared).getValue(DATA));
    assertEquals(FROM_INSTANCE, preferences(oneEmpty).getValue(DATA));
    assertNotNull(preferences(oneEmpty).getPreference(EXTRA));
    assertNull(preferences(otherName).getPreference(EXTRA));
    verify(sectionTemplateStorage, times(1)).getSectionTemplates();
    verify(portletInstanceStorage, times(1)).getPortletInstances();
  }

  @ParameterizedTest
  @CsvSource({ "page,false", "page,true", "site,false", "site,true" })
  void aLayoutSaveKeepsEveryValueOfAnAdministrator(String layout, boolean publish) throws Exception {
    Application changed = window(WIDGET, DATA, "new value");
    Application otherPortlet = window(OTHER, DATA, "other value");

    save(layout, publish, ADMIN, changed, otherPortlet);

    assertEquals("new value", preferences(changed).getValue(DATA));
    assertEquals("other value", preferences(otherPortlet).getValue(DATA));
    verifyNothingRead();
  }

  @ParameterizedTest
  @CsvSource({ "page,false", "page,true", "site,false", "site,true" })
  void aLayoutSaveReadsNoStoredValueWithoutAValueToCheck(String layout, boolean publish) throws Exception {
    save(layout,
         publish,
         EDITOR,
         window(PLAIN, DATA, "any"),
         window(WIDGET, DATA, null, "widgetId", "7"),
         window(WIDGET, "widgetId", "7"),
         window(WIDGET));

    verifyNothingRead();
  }

  @ParameterizedTest
  @CsvSource({ "page", "site" })
  void theSettingsCallRefusesAnotherValueFromAnotherUser(String layout) {
    Application window = storedWindow(layout, stored(DATA, "stored", "widgetId", "7"));

    for (boolean keepExisting : new boolean[] { true, false }) {
      assertThrows(IllegalAccessException.class,
                   () -> set(layout, EDITOR, keepExisting, preference("widgetId", "8"), preference(DATA, "other")));
      assertThrows(IllegalAccessException.class,
                   () -> set(layout, EDITOR, keepExisting, preference(DATA, "stored"), preference(DATA, "other")));
    }

    verify(layoutService, never()).save(eq(window.getState()), any(Portlet.class));
  }

  @ParameterizedTest
  @CsvSource({ "page", "site" })
  void theSettingsCallRefusesAFirstValueFromAnotherUser(String layout) {
    Application window = storedWindow(layout, stored("widgetId", "7"));

    for (boolean keepExisting : new boolean[] { true, false }) {
      assertThrows(IllegalAccessException.class, () -> set(layout, EDITOR, keepExisting, preference(DATA, "first")));
    }

    verify(layoutService, never()).save(eq(window.getState()), any(Portlet.class));
  }

  @ParameterizedTest
  @CsvSource({ "page,true", "page,false", "site,true", "site,false" })
  void theSettingsCallAcceptsTheStoredValueAndNull(String layout, boolean keepExisting) throws Exception {
    Application window = storedWindow(layout, stored(DATA, "stored"));

    set(layout, EDITOR, keepExisting, preference(DATA, "stored"), preference("widgetId", "8"));

    verifySaved(window, DATA, "stored");
    verifySaved(window, "widgetId", "8");

    set(layout, EDITOR, keepExisting, preference(DATA, null));

    verifySaved(window, DATA, null);
  }

  @ParameterizedTest
  @CsvSource({ "page", "site" })
  void theSettingsCallKeepsTheStoredValueWhenTheWholeSetIsReplaced(String layout) throws Exception {
    Application window = storedWindow(layout, stored(DATA, "stored", "widgetId", "7", "removed", "yes"));

    set(layout, EDITOR, false, preference("widgetId", "8"));

    verify(layoutService).save(eq(window.getState()),
                               argThat((Portlet saved) -> "stored".equals(saved.getValue(DATA))
                                                          && "8".equals(saved.getValue("widgetId"))
                                                          && saved.getPreference("removed") == null));
  }

  @ParameterizedTest
  @CsvSource({ "page,true", "page,false", "site,true", "site,false" })
  void theSettingsCallAcceptsEveryValueOfAnAdministrator(String layout, boolean keepExisting) throws Exception {
    Application window = storedWindow(layout, stored(DATA, "stored"));

    set(layout, ADMIN, keepExisting, preference(DATA, "other"));

    verifySaved(window, DATA, "other");
  }

  @Test
  void theSettingsCallReplacesTheWholeSetOfAnAdministrator() throws Exception {
    Application window = storedWindow("page", stored(DATA, "stored"));

    set("page", ADMIN, false, preference("widgetId", "8"));

    verify(layoutService).save(eq(window.getState()), argThat((Portlet saved) -> saved.getPreference(DATA) == null));
  }

  private void verifyNothingRead() {
    verify(sectionTemplateStorage, never()).getSectionTemplates();
    verify(portletInstanceStorage, never()).getPortletInstances();
  }

  private void verifySaved(Application window, String name, String value) {
    verify(layoutService, org.mockito.Mockito.atLeastOnce()).save(eq(window.getState()),
                                                                  argThat((Portlet saved) -> saved.getPreference(name) != null
                                                                                             && java.util.Objects.equals(value,
                                                                                                                         saved.getValue(name))));
  }

  private void save(String layout, boolean publish, String username, Application... windows) throws Exception {
    Container cell = container(windows);
    Container section = container(cell);
    if ("page".equals(layout)) {
      Page existingPage = new Page();
      existingPage.setChildren(new ArrayList<>());
      when(layoutService.getPage(PAGE_KEY)).thenReturn(existingPage);
      when(aclService.canEditPage(PAGE_KEY, username)).thenReturn(true);
      Page page = new Page();
      page.setChildren(new ArrayList<>(List.of(section)));
      pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, publish, username);
    } else {
      PortalConfig existingSite = new PortalConfig(PortalConfig.PORTAL_TYPE, "test");
      existingSite.setPortalLayout(container());
      when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(existingSite);
      when(aclService.canEditSite(SITE_KEY, username)).thenReturn(true);
      PortalConfig site = new PortalConfig(PortalConfig.PORTAL_TYPE, "test");
      site.setPortalLayout(container(section));
      siteLayoutService.updateSiteLayout(SITE_KEY, site, publish, username);
    }
  }

  private Application storedWindow(String layout, Portlet stored) {
    Application window = new Application("31");
    window.setState(new PersistentApplicationState("31"));
    Container section = container(container(window));
    if ("page".equals(layout)) {
      Page page = new Page();
      page.setChildren(new ArrayList<>(List.of(section)));
      when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
      when(aclService.canEditPage(PAGE_KEY, EDITOR)).thenReturn(true);
      when(aclService.canEditPage(PAGE_KEY, ADMIN)).thenReturn(true);
    } else {
      PortalConfig site = new PortalConfig(PortalConfig.PORTAL_TYPE, "test");
      site.setPortalLayout(section);
      when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
      when(aclService.canEditSite(SITE_KEY, EDITOR)).thenReturn(true);
      when(aclService.canEditSite(SITE_KEY, ADMIN)).thenReturn(true);
    }
    when(layoutService.getId(window.getState())).thenReturn(WIDGET);
    // a copy at each load, as the storage answers
    when(layoutService.load(window.getState())).thenAnswer(invocation -> copy(stored));
    return window;
  }

  private void set(String layout,
                   String username,
                   boolean keepExisting,
                   PortletInstancePreference... preferences) throws Exception {
    if ("page".equals(layout)) {
      pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 31, List.of(preferences), username, keepExisting);
    } else {
      siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, List.of(preferences), username, keepExisting);
    }
  }

  private static Portlet stored(String... namesAndValues) {
    Portlet preferences = new Portlet();
    for (int i = 0; i < namesAndValues.length; i += 2) {
      preferences.setValue(namesAndValues[i], namesAndValues[i + 1]);
    }
    return preferences;
  }

  private static Portlet copy(Portlet preferences) {
    Portlet copy = new Portlet();
    preferences.forEach(p -> copy.setValue(p.getName(), p.getValue()));
    return copy;
  }

  private static PortletInstancePreference preference(String name, String value) {
    return new PortletInstancePreference(name, value);
  }

  private static Application window(String contentId, String... namesAndValues) {
    Application application = new Application();
    application.setState(namesAndValues.length == 0 ? new TransientApplicationState(contentId) :
                                                     new TransientApplicationState(contentId, stored(namesAndValues)));
    return application;
  }

  private static Portlet preferences(Application window) {
    return (Portlet) ((TransientApplicationState) window.getState()).getContentState();
  }

  private static Container container(ModelObject... children) {
    Container container = new Container();
    container.setChildren(new ArrayList<>(Arrays.asList(children)));
    return container;
  }

  private static SectionTemplate template(long id, String content) {
    SectionTemplate template = new SectionTemplate();
    template.setId(id);
    template.setContent(content);
    return template;
  }

  private static String sectionContent(String contentId, String value) {
    LayoutModel window = new LayoutModel();
    window.setContentId(contentId);
    window.setPreferences(List.of(new PortletInstancePreference(DATA, value)));
    LayoutModel cell = new LayoutModel();
    cell.setChildren(List.of(window));
    LayoutModel section = new LayoutModel();
    section.setChildren(List.of(cell));
    return JsonUtils.toJsonString(section);
  }

}
