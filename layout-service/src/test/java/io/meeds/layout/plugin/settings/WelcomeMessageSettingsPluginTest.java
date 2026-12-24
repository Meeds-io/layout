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

import static java.util.Map.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;

import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.social.cms.service.WindowKindService;
import io.meeds.social.hidden.service.HiddenApplicationService;
import io.meeds.social.hidden.service.HiddenApplicationService.WindowWrite;
import io.meeds.social.welcome.model.WelcomeMessageSettings;

import jakarta.annotation.PostConstruct;

@ExtendWith(MockitoExtension.class)
class WelcomeMessageSettingsPluginTest {

  private static final String        USERNAME = "mary";

  private static final String        PAGE     = "portal::classic::home";

  private static final String        TYPE     = "welcomeMessage";

  private static final String        NAME     = "Untitled-1";

  @Mock
  private WindowKindService          windowKindService;

  @Mock
  private LocaleConfigService        localeConfigService;

  @Mock
  private ApplicationSettingsService applicationSettingsService;

  @Mock
  private HiddenApplicationService   hiddenApplicationService;

  @InjectMocks
  private WelcomeMessageSettingsPlugin plugin;

  @BeforeEach
  void setUp() {
    LocaleConfig english = localeConfig(Locale.ENGLISH);
    LocaleConfig brazilian = localeConfig(Locale.of("pt", "BR"));
    lenient().when(localeConfigService.getLocalConfigs()).thenReturn(List.of(english, brazilian));
    lenient().when(localeConfigService.getDefaultLocaleConfig()).thenReturn(english);
    lenient().when(windowKindService.canEditPageWindowSettings(PAGE, USERNAME)).thenReturn(true);
    lenient().when(windowKindService.canEditSettings(TYPE, NAME, USERNAME)).thenReturn(true);
    lenient().when(hiddenApplicationService.canView(TYPE, NAME, USERNAME)).thenReturn(true);
    // The service runs the window write inside its transaction
    lenient().doAnswer(invocation -> {
      invocation.getArgument(3, WindowWrite.class).write();
      return null;
    }).when(hiddenApplicationService).setHideAllowed(any(), any(), anyBoolean(), any());
    // Stubbed for the save checks to report this call: strict stubs would fail it before them
    lenient().doNothing().when(hiddenApplicationService).setHideAllowed(any(), any(), anyBoolean());
  }

  /** A viewer gets the option the block applies, and changing it needs the right to edit that block */
  @Test
  void theHidingOfAWindowTheUserCannotEditIsReadButNotChanged() throws Exception {
    when(windowKindService.canEditSettings(TYPE, NAME, USERNAME)).thenReturn(false);
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    ApplicationSettingsContext context = context("{\"allowHiding\":false}");
    assertEquals(true, plugin.read(context).get("allow_hiding"));

    Map<String, Object> settings = Map.of("allow_hiding", false);
    assertThrows(IllegalAccessException.class, () -> plugin.apply(context, settings));
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean(), any());
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  /** The tools check a whole call before its first write: the validation refuses the window too */
  @Test
  void aCallIsRefusedAtTheValidationOfAWindowWhoseHidingTheUserCannotChange() throws Exception {
    when(windowKindService.canEditSettings(TYPE, "Untitled-2", USERNAME)).thenReturn(false);
    ApplicationSettingsService service = new ApplicationSettingsService();
    service.addPlugin(plugin);
    ApplicationSettingsContext editable = context("{\"allowHiding\":false}");
    ApplicationSettingsContext notEditable = context("{\"allowHiding\":false}");
    notEditable.setPreferences(Map.of("settings", "{\"allowHiding\":false}", "name", "Untitled-2"));
    editable.setContentId("social/WelcomeMessage");
    notEditable.setContentId("social/WelcomeMessage");
    Map<String, Object> settings = Map.of("allow_hiding", true);

    service.validate(List.of(editable), List.of(settings), List.of("1"));
    assertThrows(IllegalAccessException.class,
                 () -> service.validate(List.of(editable, notEditable), List.of(settings, settings), List.of("1", "2")));
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean(), any());
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  /** A window not displayed yet has no name: the tools read the option its settings carry */
  @Test
  void aWindowWithNoNameIsReadWithTheHidingOfItsSettings() {
    ApplicationSettingsContext context = context(null);
    context.setPreferences(Map.of("settings", "{\"allowHiding\":true}"));
    assertEquals(true, plugin.read(context).get("allow_hiding"));
    verifyNoInteractions(hiddenApplicationService);
  }

  /** A draft's window keeps the name of the window it copies, so its change applies by that name */
  @Test
  void changingTheHidingOnADraftAppliesItByTheWindowName() throws Exception {
    String draftPage = "draft::portal_classic_draft_mary::home";
    when(windowKindService.canEditPageWindowSettings(draftPage, USERNAME)).thenReturn(true);
    ApplicationSettingsContext draft = context("{\"allowHiding\":false}");
    draft.setPageReference(draftPage);

    Map<String, String> preferences = applied(draft, Map.of("allow_hiding", true));
    verify(hiddenApplicationService).setHideAllowed(eq(TYPE), eq(NAME), eq(true), any());
    assertEquals(true, WelcomeMessageSettings.parse(preferences.get("settings")).getAllowHiding());
  }

  /** A reader who cannot view the block its name designates gets the settings' key */
  @Test
  void aReaderWhoCannotViewTheBlockGetsTheSettingsKey() {
    when(hiddenApplicationService.canView(TYPE, NAME, USERNAME)).thenReturn(false);
    lenient().when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    assertEquals(false, plugin.read(context("{\"allowHiding\":false}")).get("allow_hiding"));
    verify(hiddenApplicationService, never()).isHideAllowed(any(), any());
  }

  @Test
  void registersItselfForItsPortlet() throws Exception {
    plugin.init();
    verify(applicationSettingsService).addPlugin(plugin);
    assertTrue(JsonPreferenceSettingsPlugin.class.getMethod("init").isAnnotationPresent(PostConstruct.class));
    assertEquals("WelcomeMessage", plugin.getPortletName());
    assertTrue(plugin.isConfigurableInSiteContainer());
  }

  @Test
  void schemaHoldsTheOptionsRead() {
    assertEquals(plugin.read(context(null)).keySet(), ((Map<?, ?>) plugin.getSettingsSchema().get("properties")).keySet());
    assertEquals(((Map<?, ?>) plugin.read(context(null)).get("desktop")).keySet(),
                 ((Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) plugin.getSettingsSchema().get("properties")).get("desktop")).get("properties")).keySet());
  }

  @Test
  void readsTheDefaultSettingsWhenNoneOrUnreadable() {
    Map<String, Object> settings = plugin.read(context(null));
    assertEquals(false, settings.get("allow_hiding"));
    assertEquals(Map.ofEntries(entry("show_avatar", true),
                               entry("avatar_size", 64),
                               entry("avatar_position", "above"),
                               entry("show_text", true),
                               entry("text", "hello"),
                               entry("custom_text", Map.of()),
                               entry("show_first_name", true),
                               entry("show_date", true),
                               entry("show_subtitle", true),
                               entry("subtitle", Map.of()),
                               entry("alignment", "center")),
                 settings.get("desktop"));
    assertEquals(settings, plugin.read(context("{not json")));
  }

  @Test
  void refusesWhatTheDrawerDoesNotOffer() {
    ApplicationSettingsContext context = context(null);
    assertRefused(context, Map.of("title", "x"), "title");
    assertRefused(context, Map.of("allow_hiding", "true"), "allow_hiding");
    assertRefused(context, Map.of("desktop", true), "desktop");
    assertRefused(context, Map.of("desktop", Map.of("color", "red")), "desktop.color");
    assertRefused(context, Map.of("desktop", Map.of("avatar_size", 24)), "desktop.avatar_size");
    assertRefused(context, Map.of("mobile", Map.of("avatar_size", 168)), "mobile.avatar_size");
    assertRefused(context, Map.of("mobile", Map.of("avatar_size", 44)), "mobile.avatar_size");
    assertRefused(context, Map.of("mobile", Map.of("avatar_size", 40.5)), "mobile.avatar_size");
    assertRefused(context, Map.of("mobile", Map.of("avatar_position", "after")), "mobile.avatar_position");
    assertRefused(context, Map.of("mobile", Map.of("text", "bye")), "mobile.text");
    assertRefused(context, Map.of("mobile", Map.of("custom_text", Map.of("de", "Hallo"))), "mobile.custom_text");
    assertRefused(context, Map.of("mobile", Map.of("custom_text", Map.of("en", "x".repeat(256)))), "mobile.custom_text");
    assertRefused(context, Map.of("mobile", Map.of("show_date", "true")), "mobile.show_date");
    assertRefused(context, Map.of("mobile", Map.of("show_subtitle", 1)), "mobile.show_subtitle");
    assertRefused(context, Map.of("mobile", Map.of("subtitle", Map.of("de", "Hallo"))), "mobile.subtitle");
    assertRefused(context, Map.of("mobile", Map.of("subtitle", Map.of("en", "x".repeat(256)))), "mobile.subtitle");
    assertRefused(context, Map.of("mobile", Map.of("alignment", "justify")), "mobile.alignment");
  }

  /**
   * One range per device, the drawer's, through social's check: the drawer and
   * the tools accept the same sizes, and a size stored off the picker's steps
   * is sent back as it is
   */
  @Test
  void acceptsTheAvatarSizesOfTheDevicePicker() throws Exception {
    ApplicationSettingsContext context = context(null);
    plugin.validate(context, Map.of("mobile", Map.of("avatar_size", 24)));
    assertRefused(context, Map.of("mobile", Map.of("avatar_size", 72)), "mobile.avatar_size");

    ApplicationSettingsContext storedMobile = context("{\"mobile\":{\"avatarSize\":24}}");
    plugin.validate(storedMobile, Map.of("mobile", Map.of("avatar_size", 24, "alignment", "left")));
    ApplicationSettingsContext offStep = context("{\"desktop\":{\"avatarSize\":44}}");
    plugin.validate(offStep, Map.of("desktop", Map.of("avatar_size", 44, "alignment", "left")));
    assertRefused(offStep, Map.of("desktop", Map.of("avatar_size", 52)), "desktop.avatar_size");
  }

  @Test
  void customTextShownNeedsTheDefaultLanguage() throws Exception {
    ApplicationSettingsContext context = context(null);
    assertRefused(context, Map.of("desktop", Map.of("text", "custom")), "desktop.custom_text");
    assertRefused(context,
                  Map.of("desktop", Map.of("text", "custom", "custom_text", Map.of("pt-BR", "Oi"))),
                  "desktop.custom_text");
    plugin.validate(context, Map.of("desktop", Map.of("text", "custom", "show_text", false)));
    plugin.validate(context, Map.of("desktop", Map.of("text", "custom", "custom_text", Map.of("pt-BR", "Oi", "en", "Hey"))));
  }

  @Test
  void onlyTheEditorsOfThePageConfigure() throws Exception {
    Map<String, Object> settings = Map.of("allow_hiding", true);
    ApplicationSettingsContext otherPage = context(null);
    otherPage.setPageReference("portal::classic::other");
    ApplicationSettingsContext noPage = context(null);
    noPage.setPageReference(null);
    ApplicationSettingsContext noUser = context(null);
    noUser.setUsername(null);
    for (ApplicationSettingsContext context : List.of(otherPage, noPage, noUser)) {
      assertThrows(IllegalAccessException.class, () -> plugin.validate(context, settings));
      assertThrows(IllegalAccessException.class, () -> plugin.apply(context, settings));
    }
    noPage.setSiteContainer(true);
    assertEquals("not configurable before the site has a page: application",
                 assertThrows(IllegalArgumentException.class, () -> plugin.validate(noPage, settings)).getMessage());
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @Test
  void settingsSentBackUnchangedWriteNothing() throws Exception {
    // Custom text without the default language, in a language since removed, and a size between two steps
    ApplicationSettingsContext context = context("{\"allowHiding\":true,\"desktop\":{\"avatarSize\":50,\"text\":\"custom\",\"customText\":{\"de\":\"Hallo\"}}}");
    Map<String, Object> settings = plugin.read(context);
    plugin.validate(context, settings);
    plugin.apply(context, settings);
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @Test
  void changesOnlyTheGivenOptions() throws Exception {
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    ApplicationSettingsContext context = context("{\"allowHiding\":true,\"desktop\":{\"avatarSize\":80,\"text\":\"hi\",\"showDate\":false,\"showSubtitle\":true,"
        + "\"subtitle\":{\"en\":\"Ready?\"},\"alignment\":\"right\"},\"mobile\":{\"showText\":false}}");
    Map<?, ?> desktop = (Map<?, ?>) plugin.read(context).get("desktop");
    assertEquals(false, desktop.get("show_date"));
    assertEquals(true, desktop.get("show_subtitle"));
    Map<String, String> preferences = applied(context, Map.of("desktop", Map.of("avatar_position", "before")));
    WelcomeMessageSettings expected = WelcomeMessageSettings.parse(context.getPreferences().get("settings"));
    expected.getDesktop().setAvatarPosition("before");
    assertEquals(Map.of("settings", preferences.get("settings")), preferences);
    assertEquals(expected, WelcomeMessageSettings.parse(preferences.get("settings")));
  }

  @Test
  void changesTheDateTheSubtitleAndTheAlignment() throws Exception {
    Map<String, String> preferences = applied(context(null),
                                              Map.of("mobile",
                                                     Map.of("show_date", true,
                                                            "show_subtitle", true,
                                                            "subtitle", Map.of("pt-BR", "Oi"),
                                                            "alignment", "right")));
    WelcomeMessageSettings expected = WelcomeMessageSettings.parse(null);
    expected.getMobile().setShowDate(true);
    expected.getMobile().setShowSubtitle(true);
    expected.getMobile().setSubtitle(Map.of("pt-BR", "Oi"));
    expected.getMobile().setAlignment("right");
    assertEquals(expected, WelcomeMessageSettings.parse(preferences.get("settings")));
  }

  /**
   * Kept by the window's name, which a draft shares with its live window, the
   * option applies to users at once; the window keeps its name, and its
   * settings carry the option to a copy
   */
  @Test
  void changingTheHidingAppliesItByTheWindowName() throws Exception {
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    Map<String, String> preferences = applied(context("{\"allowHiding\":true}"), Map.of("allow_hiding", false));
    assertEquals(Map.of("settings", preferences.get("settings")), preferences);
    assertEquals(false, WelcomeMessageSettings.parse(preferences.get("settings")).getAllowHiding());
    verify(hiddenApplicationService).setHideAllowed(eq(TYPE), eq(NAME), eq(false), any());
  }

  /** A failing hiding write leaves the settings unwritten */
  @Test
  void aFailingHidingWriteWritesNoSetting() throws Exception {
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    doThrow(new IllegalStateException("Cannot write the setting")).when(hiddenApplicationService)
                                                                    .setHideAllowed(eq(TYPE), eq(NAME), eq(false), any());
    ApplicationSettingsContext context = context("{\"allowHiding\":true}");

    assertThrows(IllegalStateException.class, () -> plugin.apply(context, Map.of("allow_hiding", false, "mobile", Map.of("show_date", true))));

    verify(applicationSettingsService, never()).updatePreferences(any(), any());
    verifyNoHidingWriteOutsideTheSave();
  }

  /** The window is written inside the hiding service's transaction, never beside it */
  @Test
  void theWindowIsWrittenInTheTransactionOfTheHiding() throws Exception {
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    doNothing().when(hiddenApplicationService).setHideAllowed(eq(TYPE), eq(NAME), eq(false), any());

    plugin.apply(context("{\"allowHiding\":true}"), Map.of("allow_hiding", false));

    verify(applicationSettingsService, never()).updatePreferences(any(), any());
    verifyNoHidingWriteOutsideTheSave();
  }

  /** A refused window write fails the save with its own error, which rolls the hiding back */
  @Test
  void aRefusedWindowWriteFailsTheSaveWithItsError() throws Exception {
    when(hiddenApplicationService.isHideAllowed(TYPE, NAME)).thenReturn(true);
    ApplicationSettingsContext context = context("{\"allowHiding\":true}");
    doThrow(new IllegalAccessException("not allowed")).when(applicationSettingsService).updatePreferences(eq(context), any());

    assertThrows(IllegalAccessException.class, () -> plugin.apply(context, Map.of("allow_hiding", false)));
    verifyNoHidingWriteOutsideTheSave();
  }

  /** The option kept by name wins over the one the settings still carry */
  @Test
  void readsAndChangesTheHidingKeptByTheWindowName() throws Exception {
    ApplicationSettingsContext context = context("{\"allowHiding\":true}");
    assertEquals(false, plugin.read(context).get("allow_hiding"));

    applied(context, Map.of("allow_hiding", true));
    verify(hiddenApplicationService).setHideAllowed(eq(TYPE), eq(NAME), eq(true), any());
  }

  @Test
  void otherOptionsLeaveTheHidingAsItIs() throws Exception {
    applied(context("{\"allowHiding\":true}"), Map.of("mobile", Map.of("show_date", true)));
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean(), any());
  }

  /** A window not displayed yet has no name: it takes the option its settings carry at its first display */
  @Test
  void aWindowWithNoNameKeepsTheHidingInItsSettings() throws Exception {
    Map<String, String> preferences = applied(context(null), Map.of("allow_hiding", true));
    assertEquals(true, WelcomeMessageSettings.parse(preferences.get("settings")).getAllowHiding());
    verifyNoInteractions(hiddenApplicationService);
  }

  @Test
  void onlyTheEditorsOfTheSiteConfigureItsLayout() throws Exception {
    SiteKey site = SiteKey.portal("classic");
    lenient().when(windowKindService.canEditSiteLayoutWindowSettings(site, USERNAME)).thenReturn(true);
    ApplicationSettingsContext siteWindow = context(null);
    siteWindow.setSiteContainer(true);
    siteWindow.setSiteKey(site);
    Map<String, Object> settings = Map.of("allow_hiding", true);
    ApplicationSettingsContext otherSite = context(null);
    otherSite.setSiteContainer(true);
    otherSite.setSiteKey(SiteKey.portal("other"));

    plugin.validate(siteWindow, settings);
    assertThrows(IllegalAccessException.class, () -> plugin.validate(otherSite, settings));
    assertThrows(IllegalAccessException.class, () -> plugin.apply(otherSite, settings));
    verify(windowKindService, never()).canEditPageWindowSettings(any(), any());
  }

  /** A save writes Allow hiding in the transaction of the window write, which the three-argument call is outside */
  private void verifyNoHidingWriteOutsideTheSave() {
    verify(hiddenApplicationService, never()).setHideAllowed(any(), any(), anyBoolean());
  }

  private void assertRefused(ApplicationSettingsContext context, Map<String, Object> settings, String option) {
    assertEquals("value is not accepted for " + option,
                 assertThrows(IllegalArgumentException.class, () -> plugin.validate(context, settings)).getMessage());
  }

  @SuppressWarnings("unchecked")
  private Map<String, String> applied(ApplicationSettingsContext context, Map<String, Object> settings) throws Exception {
    plugin.validate(context, settings);
    plugin.apply(context, settings);
    verifyNoHidingWriteOutsideTheSave();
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
