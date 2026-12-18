/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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
package io.meeds.layout.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.localization.LocaleContextInfoUtils;
import org.exoplatform.services.security.ConversationState;
import org.exoplatform.services.security.Identity;

import io.meeds.layout.constant.ThemePart;
import io.meeds.layout.constant.ThemeVersion;
import io.meeds.layout.model.BrandingImagesDescription;
import io.meeds.layout.model.NavigationDisplayDescription;
import io.meeds.layout.model.SidebarDisplayOptions;
import io.meeds.layout.model.ThemeDescription;
import io.meeds.layout.model.ThemeSummary;
import io.meeds.layout.model.ThemesDescription;
import io.meeds.layout.model.TopbarDisplayOptions;
import io.meeds.layout.service.NavigationDisplayService;
import io.meeds.layout.service.ThemeAdministrationService;

import lombok.SneakyThrows;

@SpringBootTest(classes = { BrandingMcpTool.class })
@ActiveProfiles("mcp-server")
@ExtendWith(MockitoExtension.class)
public class BrandingMcpToolTest {

  private static final String        USER  = "john";

  private static final ThemeDescription THEME = new ThemeDescription(2,
                                                                     "Night",
                                                                     false,
                                                                     true,
                                                                     true,
                                                                     Map.of(),
                                                                     Map.of("colors", Map.of("primaryColor", "#123456")),
                                                                     Map.of("colors", Map.of("primaryColor", "#5a7a99")),
                                                                     List.of(),
                                                                     List.of(),
                                                                     List.of("primaryColor"));

  @MockitoBean
  private ThemeAdministrationService themeAdministrationService;

  @MockitoBean
  private NavigationDisplayService   navigationDisplayService;

  @Autowired
  private BrandingMcpTool            tool;

  private ConversationState          conversationState;

  @BeforeEach
  public void setUp() {
    Identity identity = mock(Identity.class);
    lenient().when(identity.getUserId()).thenReturn(USER);
    conversationState = mock(ConversationState.class);
    lenient().when(conversationState.getIdentity()).thenReturn(identity);
  }

  @Test
  public void readsActAsTheCurrentUser() throws Exception {
    ThemesDescription themes = new ThemesDescription(List.of(new ThemeSummary(1, "Default Theme", true, false, false)), "light_and_dark");
    when(themeAdministrationService.getThemes(USER)).thenReturn(themes);
    when(themeAdministrationService.getTheme(2L, USER)).thenReturn(THEME);
    when(themeAdministrationService.getTheme(null, USER)).thenReturn(THEME);

    assertEquals(themes, asUser(() -> tool.listThemes()));
    assertEquals(THEME, asUser(() -> tool.getTheme(2L)));
    assertEquals(THEME, asUser(() -> tool.getTheme(null)));
  }

  @Test
  public void createThemeReadsAnOmittedSetInUseAsFalse() throws Exception {
    when(themeAdministrationService.createTheme("Night", 1L, false, USER)).thenReturn(THEME);
    when(themeAdministrationService.createTheme("Night", null, true, USER)).thenReturn(THEME);

    assertEquals(THEME, asUser(() -> tool.createTheme("Night", 1L, null)));
    assertEquals(THEME, asUser(() -> tool.createTheme("Night", null, true)));
  }

  @Test
  public void updateThemeParsesThePartAndTheVersion() throws Exception {
    Map<String, String> options = Map.of("primaryColor", "#123456");
    List<String> reset = List.of("secondaryColor");
    when(themeAdministrationService.updateTheme(2L, ThemePart.COLORS, ThemeVersion.DARK, options, reset, "Night", true, USER))
                                   .thenReturn(THEME);
    when(themeAdministrationService.updateTheme(null, ThemePart.FONT, ThemeVersion.LIGHT, null, null, null, false, USER))
                                   .thenReturn(THEME);

    assertEquals(THEME, asUser(() -> tool.updateTheme(2L, "Colors", "Dark", options, reset, "Night", true)));
    assertEquals(THEME, asUser(() -> tool.updateTheme(null, "font", null, null, null, null, null)));
  }

  @Test
  public void updateThemeNeedsNoPartForARenameOrTheThemeInUse() throws Exception {
    when(themeAdministrationService.updateTheme(2L, null, ThemeVersion.LIGHT, null, List.of(), "Night", true, USER)).thenReturn(THEME);

    assertEquals(THEME, asUser(() -> tool.updateTheme(2L, null, null, null, List.of(), "Night", true)));
  }

  @Test
  public void partOrVersionOutsideTheVocabularyIsRefusedBeforeTheService() {
    Map<String, String> options = Map.of("primaryColor", "#123456");
    assertEquals(ThemePart.PART_NOT_ACCEPTED,
                 assertThrows(IllegalArgumentException.class,
                              () -> asUser(() -> tool.updateTheme(null, "logo", null, options, null, null, null))).getMessage());
    assertEquals(ThemePart.PART_NOT_ACCEPTED,
                 assertThrows(IllegalArgumentException.class,
                              () -> asUser(() -> tool.updateTheme(null, null, null, options, null, null, null))).getMessage());
    assertEquals(ThemePart.PART_NOT_ACCEPTED,
                 assertThrows(IllegalArgumentException.class,
                              () -> asUser(() -> tool.updateTheme(null, null, null, null, List.of("primaryColor"), null, null)))
                                                                                                                             .getMessage());
    assertEquals(ThemeVersion.VERSION_NOT_ACCEPTED,
                 assertThrows(IllegalArgumentException.class,
                              () -> asUser(() -> tool.updateTheme(null, "colors", "dim", options, null, null, null))).getMessage());
    verifyNoInteractions(themeAdministrationService);
  }

  @Test
  public void updateBrandingActsAsTheCurrentUser() throws Exception {
    BrandingImagesDescription images = new BrandingImagesDescription(List.of("logo"), List.of("dark_favicon"), false, false);
    when(themeAdministrationService.updateBranding("u1", null, null, null, List.of("dark_favicon"), USER)).thenReturn(images);

    assertEquals(images, asUser(() -> tool.updateBranding("u1", null, null, null, List.of("dark_favicon"))));
  }

  @Test
  public void updateNavigationDisplayActsAsTheCurrentUser() throws Exception {
    TopbarDisplayOptions topbar = new TopbarDisplayOptions(true, null, null, null);
    SidebarDisplayOptions sidebar = new SidebarDisplayOptions(null, List.of("icon"), "icon");
    NavigationDisplayDescription stored = new NavigationDisplayDescription(topbar, sidebar);
    when(navigationDisplayService.updateNavigationDisplay(topbar, sidebar, USER, Locale.FRENCH)).thenReturn(stored);

    assertEquals(stored, asUser(Locale.FRENCH, () -> tool.updateNavigationDisplay(topbar, sidebar)));
  }

  @Test
  public void serviceRefusalsPassUnchanged() throws Exception {
    when(themeAdministrationService.updateTheme(any(), any(), any(), any(), any(), any(), anyBoolean(), anyString()))
                                   .thenThrow(new IllegalAccessException(ThemeAdministrationService.ADMINISTRATORS_ONLY));
    when(navigationDisplayService.updateNavigationDisplay(null, null, USER, Locale.ENGLISH))
                                 .thenThrow(new ObjectNotFoundException(NavigationDisplayService.CONFIGURATION_NOT_FOUND));

    assertEquals(ThemeAdministrationService.ADMINISTRATORS_ONLY,
                 assertThrows(IllegalAccessException.class,
                              () -> asUser(() -> tool.updateTheme(null, "font", null, null, null, null, null))).getMessage());
    assertEquals(NavigationDisplayService.CONFIGURATION_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> asUser(Locale.ENGLISH, () -> tool.updateNavigationDisplay(null, null))).getMessage());
  }

  @SneakyThrows
  private <T> T asUser(Callable<T> call) {
    try (MockedStatic<ConversationState> conversation = mockStatic(ConversationState.class)) {
      conversation.when(ConversationState::getCurrent).thenReturn(conversationState);
      return call.call();
    }
  }

  @SneakyThrows
  private <T> T asUser(Locale locale, Callable<T> call) {
    try (MockedStatic<LocaleContextInfoUtils> locales = mockStatic(LocaleContextInfoUtils.class)) {
      locales.when(() -> LocaleContextInfoUtils.getUserLocale(USER)).thenReturn(locale);
      return asUser(call);
    }
  }
}
