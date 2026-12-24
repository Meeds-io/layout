/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.social.core.search.SearchConnector;
import org.exoplatform.social.core.search.SearchService;
import org.exoplatform.social.core.space.model.Space;
import org.exoplatform.social.core.space.spi.SpaceService;

import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.social.cms.service.WindowKindService;
import io.meeds.social.hidden.service.HiddenApplicationService;
import io.meeds.social.hidden.service.HiddenApplicationService.WindowWrite;
import io.meeds.social.search.model.SearchFieldSettings;

@ExtendWith(MockitoExtension.class)
class SearchFieldSettingsPluginTest {

  private static final String        USERNAME = "mary";

  private static final String        PAGE     = "portal::classic::home";

  @Mock
  private WindowKindService          windowKindService;

  @Mock
  private LocaleConfigService        localeConfigService;

  @Mock
  private ApplicationSettingsService applicationSettingsService;

  @Mock
  private SpaceService               spaceService;

  @Mock
  private SearchService              searchService;

  @Mock
  private HiddenApplicationService   hiddenApplicationService;

  @InjectMocks
  private SearchFieldSettingsPlugin  plugin;

  @BeforeEach
  void setUp() {
    LocaleConfig english = localeConfig(Locale.ENGLISH);
    LocaleConfig brazilian = localeConfig(Locale.of("pt", "BR"));
    lenient().when(localeConfigService.getLocalConfigs()).thenReturn(List.of(english, brazilian));
    lenient().when(localeConfigService.getDefaultLocaleConfig()).thenReturn(english);
    lenient().when(windowKindService.canEditPageWindowSettings(PAGE, USERNAME)).thenReturn(true);
    lenient().when(windowKindService.canEditSettings("searchField", "Untitled-1", USERNAME)).thenReturn(true);
    lenient().when(hiddenApplicationService.canView("searchField", "Untitled-1", USERNAME)).thenReturn(true);
    // The service runs the window write inside its transaction
    lenient().doAnswer(invocation -> {
      invocation.getArgument(3, WindowWrite.class).write();
      return null;
    }).when(hiddenApplicationService).setHideAllowed(any(), any(), anyBoolean(), any());
    Space own = new Space();
    own.setId("5");
    Space other = new Space();
    other.setId("6");
    lenient().when(spaceService.getSpaceById(5L)).thenReturn(own);
    lenient().when(spaceService.getSpaceById(6L)).thenReturn(other);
    lenient().when(spaceService.isMember(own, USERNAME)).thenReturn(true);
    SearchConnector connector = mock(SearchConnector.class);
    lenient().when(connector.getName()).thenReturn("news");
    lenient().when(searchService.getEnabledConnectors(USERNAME)).thenReturn(Set.of(connector));
  }

  @Test
  void registersItselfForItsPortlet() {
    plugin.init();
    verify(applicationSettingsService).addPlugin(plugin);
    assertEquals("SearchField", plugin.getPortletName());
    assertEquals(plugin.read(context(null)).keySet(), ((Map<?, ?>) plugin.getSettingsSchema().get("properties")).keySet());
  }

  @Test
  void readsTheDefaultSettingsWhenNone() {
    assertEquals(Map.of("space_ids",
                        List.of(),
                        "other_spaces_count",
                        0,
                        "other_spaces",
                        "keep",
                        "content_types",
                        List.of(),
                        "placeholder",
                        Map.of(),
                        "show_filter_icon",
                        true,
                        "allow_hiding",
                        false),
                 plugin.read(context(null)));
  }

  @Test
  void refusesWhatTheDrawerDoesNotOffer() {
    ApplicationSettingsContext context = context(null);
    assertRefused(context, Map.of("title", "x"), "title");
    assertRefused(context, Map.of("space_ids", "5"), "space_ids");
    assertRefused(context, Map.of("space_ids", List.of(0)), "space_ids");
    assertRefused(context, Map.of("space_ids", List.of(5, 5L)), "space_ids");
    assertRefused(context, Map.of("space_ids", LongStream.rangeClosed(1, 101).boxed().toList()), "space_ids");
    assertRefused(context, Map.of("content_types", List.of("unknown")), "content_types");
    assertRefused(context, Map.of("placeholder", Map.of("pt-BR", "Buscar")), "placeholder");
    assertRefused(context, Map.of("placeholder", Map.of("de", "Suche", "en", "Search")), "placeholder");
    assertRefused(context, Map.of("placeholder", Map.of("en", "x".repeat(256))), "placeholder");
    assertRefused(context, Map.of("show_filter_icon", 1), "show_filter_icon");
    assertRefused(context, Map.of("allow_hiding", "true"), "allow_hiding");
    assertRefused(context, Map.of("other_spaces", "drop"), "other_spaces");
    assertRefused(context, Map.of("other_spaces_count", 3), "other_spaces_count");
  }

  /** As in the drawer: a content type stored before it was disabled is kept when sent back */
  @Test
  void keepsAStoredContentTypeNoLongerEnabled() throws Exception {
    ApplicationSettingsContext context = context("{\"contentTypes\":[\"former\"]}");
    plugin.validate(context, Map.of("content_types", List.of("news", "former")));
    assertRefused(context, Map.of("content_types", List.of("other")), "content_types");
  }

  /** The selected spaces the user is not a member of are counted, never listed */
  @Test
  void readsOnlyTheSpacesOfTheUser() {
    // 7 was deleted since: it is no other space
    Map<String, Object> settings = plugin.read(context("{\"spaceIds\":[6,7,5]}"));
    assertEquals(List.of(5L), settings.get("space_ids"));
    assertEquals(1, settings.get("other_spaces_count"));
  }

  @Test
  void theSpacesTheUserCannotSeeStaySelectedUnlessRemoved() throws Exception {
    Map<String, String> kept = applied(context("{\"spaceIds\":[6,7,5]}"), Map.of("space_ids", List.of()));
    assertEquals(List.of(6L), SearchFieldSettings.parse(kept.get("settings")).getSpaceIds(), "A space deleted since is dropped");

    clearInvocations(applicationSettingsService);
    Map<String, String> removed = applied(context("{\"spaceIds\":[6,5]}"), Map.of("other_spaces", "remove"));
    assertEquals(List.of(5L), SearchFieldSettings.parse(removed.get("settings")).getSpaceIds());
  }

  @Test
  void aSpaceTheUserIsNotMemberOfIsAnsweredAsMissing() {
    for (int spaceId : List.of(6, 7)) {
      assertEquals("does not exist: space",
                   assertThrows(ObjectNotFoundException.class,
                                () -> plugin.validate(context(null), Map.of("space_ids", List.of(spaceId)))).getMessage());
    }
  }

  /** Sending a selected space the user cannot see must not tell that it is selected */
  @Test
  void aSelectedSpaceTheUserIsNotMemberOfIsAnsweredAsMissing() {
    assertEquals("does not exist: space",
                 assertThrows(ObjectNotFoundException.class,
                              () -> plugin.validate(context("{\"spaceIds\":[6]}"), Map.of("space_ids", List.of(6)))).getMessage());
  }

  @Test
  void settingsSentBackUnchangedWriteNothing() throws Exception {
    // A space the user left, a content type and a language since removed
    ApplicationSettingsContext context = context("{\"spaceIds\":[6],\"contentTypes\":[\"old\"],\"placeholder\":{\"de\":\"Suche\"}}");
    Map<String, Object> settings = plugin.read(context);
    plugin.validate(context, settings);
    plugin.apply(context, settings);
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @Test
  void changesOnlyTheGivenOptions() throws Exception {
    Map<String, String> preferences = applied(context("{\"spaceIds\":[6],\"placeholder\":{\"en\":\"Find\"},\"showFilterIcon\":false}"),
                                              Map.of("space_ids", List.of(5), "content_types", List.of("news")));
    assertEquals(Map.of("settings", preferences.get("settings")), preferences);
    assertEquals(new SearchFieldSettings(List.of(6L, 5L), List.of("news"), Map.of("en", "Find"), false, false),
                 SearchFieldSettings.parse(preferences.get("settings")));
  }

  /**
   * Kept by the window's name, which a draft shares with its live window, the
   * option applies to users at once; the window keeps its name, and its
   * settings carry the option to a copy
   */
  @Test
  void theWindowKeepsItsNameWhenHidingChangesByItsName() throws Exception {
    Map<String, String> preferences = applied(context("{\"spaceIds\":[6]}"), Map.of("allow_hiding", true));
    assertEquals(Map.of("settings", preferences.get("settings")), preferences);
    assertEquals(new SearchFieldSettings(List.of(6L), List.of(), null, true, true),
                 SearchFieldSettings.parse(preferences.get("settings")));
    verify(hiddenApplicationService).setHideAllowed(eq("searchField"), eq("Untitled-1"), eq(true), any());
  }

  /** The option kept by name wins over the one the settings still carry */
  @Test
  void readsAndTurnsOffTheHidingKeptByTheWindowName() throws Exception {
    ApplicationSettingsContext context = context("{\"spaceIds\":[6],\"allowHiding\":false}");
    when(hiddenApplicationService.isHideAllowed("searchField", "Untitled-1")).thenReturn(true);
    assertEquals(true, plugin.read(context).get("allow_hiding"));

    applied(context, Map.of("allow_hiding", false));
    verify(hiddenApplicationService).setHideAllowed(eq("searchField"), eq("Untitled-1"), eq(false), any());
  }

  /** A viewer gets the option the block applies, and changing it needs the right to edit that block */
  @Test
  void theHidingOfAWindowTheUserCannotEditIsReadButNotChanged() throws Exception {
    when(windowKindService.canEditSettings("searchField", "Untitled-1", USERNAME)).thenReturn(false);
    when(hiddenApplicationService.isHideAllowed("searchField", "Untitled-1")).thenReturn(false);
    ApplicationSettingsContext context = context("{\"spaceIds\":[6],\"allowHiding\":true}");
    assertEquals(false, plugin.read(context).get("allow_hiding"));

    Map<String, Object> settings = Map.of("allow_hiding", true);
    assertThrows(IllegalAccessException.class, () -> plugin.apply(context, settings));
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean(), any());
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  /** A reader who cannot view the block its name designates gets the settings' key */
  @Test
  void aReaderWhoCannotViewTheBlockGetsTheSettingsKey() {
    when(hiddenApplicationService.canView("searchField", "Untitled-1", USERNAME)).thenReturn(false);
    assertEquals(true, plugin.read(context("{\"spaceIds\":[6],\"allowHiding\":true}")).get("allow_hiding"));
    verify(hiddenApplicationService, never()).isHideAllowed(any(), any());
  }

  @Test
  void emptyValuesRestoreTheDefaultOnes() throws Exception {
    Map<String, String> preferences = applied(context("{\"spaceIds\":[6],\"contentTypes\":[\"news\"],\"placeholder\":{\"en\":\"Find\"}}"),
                                              Map.of("space_ids",
                                                     List.of(),
                                                     "other_spaces",
                                                     "remove",
                                                     "content_types",
                                                     List.of(),
                                                     "placeholder",
                                                     Map.of()));
    assertEquals(SearchFieldSettings.parse(null), SearchFieldSettings.parse(preferences.get("settings")));
  }

  @Test
  void onlyTheEditorsOfThePageConfigure() throws Exception {
    ApplicationSettingsContext context = context(null);
    context.setPageReference("portal::classic::other");
    assertThrows(IllegalAccessException.class, () -> plugin.validate(context, Map.of("show_filter_icon", false)));
    assertThrows(IllegalAccessException.class, () -> plugin.apply(context, Map.of("show_filter_icon", false)));
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @Test
  void onlyTheEditorsOfTheSiteConfigureItsLayout() throws Exception {
    SiteKey site = SiteKey.portal("classic");
    lenient().when(windowKindService.canEditSiteLayoutWindowSettings(site, USERNAME)).thenReturn(true);
    ApplicationSettingsContext siteWindow = context(null);
    siteWindow.setSiteContainer(true);
    siteWindow.setSiteKey(site);
    Map<String, Object> settings = Map.of("show_filter_icon", false);
    ApplicationSettingsContext otherSite = context(null);
    otherSite.setSiteContainer(true);
    otherSite.setSiteKey(SiteKey.portal("other"));

    plugin.validate(siteWindow, settings);
    assertThrows(IllegalAccessException.class, () -> plugin.validate(otherSite, settings));
    assertThrows(IllegalAccessException.class, () -> plugin.apply(otherSite, settings));
    verify(windowKindService, never()).canEditPageWindowSettings(any(), any());
  }

  private void assertRefused(ApplicationSettingsContext context, Map<String, Object> settings, String option) {
    assertEquals("value is not accepted for " + option,
                 assertThrows(IllegalArgumentException.class, () -> plugin.validate(context, settings)).getMessage());
  }

  @SuppressWarnings("unchecked")
  private Map<String, String> applied(ApplicationSettingsContext context, Map<String, Object> settings) throws Exception {
    plugin.validate(context, settings);
    plugin.apply(context, settings);
    // A save writes Allow hiding in the transaction of the window write, which the three-argument call is outside
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean());
    ArgumentCaptor<Map<String, String>> preferences = ArgumentCaptor.forClass(Map.class);
    verify(applicationSettingsService).updatePreferences(eq(context), preferences.capture());
    return preferences.getValue();
  }

  private ApplicationSettingsContext context(String settings) {
    ApplicationSettingsContext context = new ApplicationSettingsContext();
    context.setPreferences(settings == null ? Map.of() : Map.of("settings", settings, "name", "Untitled-1"));
    context.setPageReference(PAGE);
    context.setUsername(USERNAME);
    return context;
  }

  private LocaleConfig localeConfig(Locale locale) {
    LocaleConfig config = mock(LocaleConfig.class);
    lenient().when(config.getLocale()).thenReturn(locale);
    return config;
  }

}
