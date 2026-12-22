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
package io.meeds.layout.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.branding.BrandingService;
import org.exoplatform.upload.UploadResource;
import org.exoplatform.upload.UploadService;

import io.meeds.layout.constant.ThemePart;
import io.meeds.layout.constant.ThemeVersion;
import io.meeds.layout.model.BrandingImagesDescription;
import io.meeds.layout.model.ThemeDescription;
import io.meeds.layout.model.ThemesDescription;
import io.meeds.portal.theme.constant.ModesOffered;
import io.meeds.portal.theme.constant.ThemeOrigin;
import io.meeds.portal.theme.constant.ThemeVariables;
import io.meeds.portal.theme.model.BrandingPublication;
import io.meeds.portal.theme.model.BrandingState;
import io.meeds.portal.theme.model.ResolvedTheme;
import io.meeds.portal.theme.model.Theme;
import io.meeds.portal.theme.model.ThemePublication;
import io.meeds.portal.theme.model.ThemeSettings;
import io.meeds.portal.theme.service.ThemeService;
import io.meeds.portal.theme.service.ThemeValueValidator;
import io.meeds.portal.theme.util.BrandingImageValidator;
import io.meeds.portal.theme.util.ThemeValueResolver;

@ExtendWith(MockitoExtension.class)
public class ThemeAdministrationServiceTest {

  private static final String      USER            = "john";

  private static final long        VERSION         = 7L;

  /**
   * The theme variables portal's branding-configuration.xml declares
   * (exo.branding.theme.variables), copied from the file at portal
   * feature/maintenance cb8f58b653: every part's options are in this list or in
   * the theme's page settings
   */
  private static final Set<String> DECLARED        = new HashSet<>(Arrays.asList(("""
      primaryColor secondaryColor greyColorLighten1 textColor borderRadius fontFamily
      topBarTextColor topBarTextFontSize topBarTextFontStyle topBarTextFontWeight topBarIconColor
      topBarBackgroundColor topBarBackgroundPosition topBarBackgroundSize topBarBackgroundImage topBarBackgroundRepeat
      sideBarTextColor sideBarTextFontSize sideBarTextFontStyle sideBarTextFontWeight
      sideBarTextSubtitleColor sideBarTextSubtitleFontSize sideBarTextSubtitleFontStyle sideBarTextSubtitleFontWeight
      sideBarIconColor
      sideBarBackgroundColor sideBarBackgroundPosition sideBarBackgroundSize sideBarBackgroundImage sideBarBackgroundRepeat
      drawerTextTitleColor drawerTextTitleFontSize drawerTextTitleFontStyle drawerTextTitleFontWeight
      drawerTextHeaderColor drawerTextHeaderFontSize drawerTextHeaderFontStyle drawerTextHeaderFontWeight
      drawerTextColor drawerTextFontSize drawerTextFontStyle drawerTextFontWeight
      drawerTextSubtitleColor drawerTextSubtitleFontSize drawerTextSubtitleFontStyle drawerTextSubtitleFontWeight
      drawerIconColor
      drawerBackgroundColor drawerBackgroundPosition drawerBackgroundSize drawerBackgroundImage drawerBackgroundRepeat
      pageMarginTop pageMarginRight pageMarginBottom pageMarginLeft
      appMarginTop appMarginRight appMarginBottom appMarginLeft
      appBorderColor appBorderSize appBoxShadow
      appBorderRadiusTopLeft appBorderRadiusTopRight appBorderRadiusBottomLeft appBorderRadiusBottomRight
      appBackgroundColor appBackgroundImage appBackgroundPosition appBackgroundSize appBackgroundRepeat appBackgroundAttachment
      appTextTitleColor appTextTitleFontSize appTextTitleFontStyle appTextTitleFontWeight
      appTextHeaderColor appTextHeaderFontSize appTextHeaderFontStyle appTextHeaderFontWeight
      appTextColor appTextFontSize appTextFontStyle appTextFontWeight
      appTextSubtitleColor appTextSubtitleFontSize appTextSubtitleFontStyle appTextSubtitleFontWeight
      appIconColor
      appTextTitleBackgroundColor appTextTitleBackgroundImage appTextTitleBackgroundPosition appTextTitleBackgroundSize
      appTextTitleBackgroundRepeat appTextTitleBackgroundPaddingTop appTextTitleBackgroundPaddingRight
      appTextTitleBackgroundPaddingBottom appTextTitleBackgroundPaddingLeft appTextTitleBackgroundRadius
      appTextHeaderBackgroundColor appTextHeaderBackgroundImage appTextHeaderBackgroundPosition appTextHeaderBackgroundSize
      appTextHeaderBackgroundRepeat appTextHeaderBackgroundPaddingTop appTextHeaderBackgroundPaddingRight
      appTextHeaderBackgroundPaddingBottom appTextHeaderBackgroundPaddingLeft appTextHeaderBackgroundRadius
      topBarSticky topBarBackgroundScrollColor
      """).trim().split("\\s+")));

  /**
   * Declared variables no drawer of the Theme Edition writes: an option in
   * no part
   */
  private static final Set<String> NEVER_IN_THE_UI = Set.of("greyColorLighten1", "textColor", "appBackgroundAttachment",
                                                            "topBarBackgroundImage");

  @Mock
  private ThemeService             themeService;

  @Mock
  private BrandingService          brandingService;

  @Mock
  private LayoutAclService         aclService;

  @Mock
  private UploadService            uploadService;

  @InjectMocks
  private ThemeAdministrationService service;

  private Theme                    defaultTheme;

  private Theme                    night;

  @BeforeEach
  public void setUp() throws Exception {
    lenient().when(aclService.isAdministrator(USER)).thenReturn(true);
    lenient().when(brandingService.getDefaultThemeStyle())
             .thenReturn(DECLARED.stream().collect(Collectors.toMap(Function.identity(), key -> "")));
    lenient().when(brandingService.getResolutionDefaults()).thenReturn(Map.of("topBarTextColor", "#20282C"));
    BrandingState state = new BrandingState();
    state.setVersion(VERSION);
    lenient().when(themeService.getState()).thenReturn(state);
    defaultTheme = theme(ThemeService.DEFAULT_THEME_ID, "Default Theme", ThemeOrigin.DEFAULT, Map.of(), Map.of(), Map.of());
    night = theme(2, "Night", ThemeOrigin.UI, Map.of("fontFamily", "Lato"), Map.of("primaryColor", "#111111"),
                  Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"));
    lenient().when(themeService.getTheme(ThemeService.DEFAULT_THEME_ID)).thenReturn(defaultTheme);
    lenient().when(themeService.getTheme(2)).thenReturn(night);
    lenient().when(themeService.getTheme(99)).thenThrow(new ObjectNotFoundException("Theme 99 not found"));
    lenient().when(themeService.getThemeInUse()).thenReturn(night);
    lenient().when(themeService.getThemes()).thenReturn(List.of(defaultTheme, night));
    lenient().when(themeService.getConfiguredSettings(defaultTheme))
             .thenReturn(new ThemeSettings(new HashMap<>(), new HashMap<>(), new HashMap<>(Map.of("topBarBackgroundColor", "#101010"))));
    lenient().when(themeService.getConfiguredSettings(night)).thenReturn(null);
    lenient().when(themeService.resolve(any(Theme.class))).thenReturn(new ResolvedTheme());
    lenient().when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(new ResolvedTheme());
  }

  @Test
  public void everyPartOptionIsADeclaredVariableOrAPageSetting() {
    Set<String> known = new HashSet<>(DECLARED);
    known.addAll(ThemeVariables.PAGE_VARIABLES);
    Set<String> inAPart = new HashSet<>();
    for (ThemePart part : ThemePart.values()) {
      Set<String> unknown = new HashSet<>(part.getThemeOptions());
      unknown.removeAll(known);
      assertTrue(unknown.isEmpty(), part + " has undeclared options " + unknown);
      assertEquals(part.getThemeOptions(), service.acceptedOptions(part));
      inAPart.addAll(part.getThemeOptions());
    }
    Set<String> left = new HashSet<>(known);
    left.removeAll(inAPart);
    assertEquals(NEVER_IN_THE_UI, left);
  }

  @Test
  public void nonAdministratorIsRefusedBeforeAnyRead() {
    when(aclService.isAdministrator(USER)).thenReturn(false);
    List<Executable> calls = List.of(() -> service.getThemes(USER),
                                     () -> service.getTheme(2L, USER),
                                     () -> service.createTheme("Day", null, true, USER),
                                     () -> service.updateTheme(2L,
                                                               ThemePart.COLORS,
                                                               ThemeVersion.DARK,
                                                               Map.of("primaryColor", "#123456"),
                                                               null,
                                                               null,
                                                               false,
                                                               USER),
                                     () -> service.updateBranding("u1", null, null, null, null, USER));
    for (Executable call : calls) {
      assertEquals(ThemeAdministrationService.ADMINISTRATORS_ONLY,
                   assertThrows(IllegalAccessException.class, call::run).getMessage());
    }
    verifyNoInteractions(themeService, brandingService, uploadService);
  }

  @Test
  public void listThemesMarksTheDefaultThemeAndTheThemeInUse() throws Exception {
    when(themeService.getModesOffered()).thenReturn(ModesOffered.LIGHT_AND_DARK);

    ThemesDescription themes = service.getThemes(USER);

    assertEquals("light_and_dark", themes.modesOffered());
    assertEquals(2, themes.themes().size());
    assertTrue(themes.themes().get(0).defaultTheme());
    assertFalse(themes.themes().get(0).inUse());
    assertFalse(themes.themes().get(0).custom());
    assertTrue(themes.themes().get(1).inUse());
    assertTrue(themes.themes().get(1).custom());
  }

  @Test
  public void getThemeGroupsTheValuesByAreaAndListsAutoAndAutomatic() throws Exception {
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getLight()
            .putAll(Map.of("fontFamily", "Lato", "primaryColor", "#111111", "secondaryColor", "#222222",
                           "topBarTextColor", "#20282C", "topBarIconColor", "#20282C", "topBarBackgroundColor", "#ffffff",
                           "topBarBackgroundPosition", "center"));
    resolved.getDark()
            .putAll(Map.of("primaryColor", "#5a7a99", "secondaryColor", "#999999", "topBarTextColor", "#eeeeee",
                           "topBarIconColor", "#E6E9EB", "topBarBackgroundColor", "#101010", "topBarBackgroundPosition", "center"));
    when(themeService.resolve(night)).thenReturn(resolved);

    ThemeDescription description = service.getTheme(null, USER);

    assertEquals(2, description.id());
    assertTrue(description.inUse());
    assertEquals("Lato", description.shared().get("font").get("fontFamily"));
    assertFalse(description.light().containsKey("font"));
    assertEquals("#111111", description.light().get("colors").get("primaryColor"));
    assertEquals("#5a7a99", description.dark().get("colors").get("primaryColor"));
    // a text colour set in neither version is Auto in both; one set in dark only is Auto in light only
    assertTrue(description.lightAuto().containsAll(List.of("topBarTextColor", "topBarIconColor")), description.lightAuto().toString());
    assertTrue(description.darkAuto().contains("topBarIconColor"), description.darkAuto().toString());
    assertFalse(description.darkAuto().contains("topBarTextColor"), description.darkAuto().toString());
    assertFalse(description.lightAuto().contains("primaryColor"), description.lightAuto().toString());
    // a dark colour nothing sets is Automatic, one set is not; the Default Theme's configured dark value counts as set;
    // a non-colour value is never Automatic
    assertEquals(List.of("primaryColor"), description.darkAutomatic());
  }

  @Test
  public void theAutoAndAutomaticListsAgreeWithThePortalsResolution() throws Exception {
    Map<String, String> defaults = new HashMap<>();
    defaults.put("primaryColor", "#3F8DBF");
    defaults.put("secondaryColor", "#FF0000");
    defaults.put("topBarBackgroundColor", "#FFFFFF");
    defaults.put("topBarBackgroundPosition", "center");
    defaults.put("sideBarBackgroundColor", "transparent");
    defaults.put("sideBarBackgroundImage", "linear-gradient(90deg, #ffffff, #000000)");
    defaults.put("drawerBackgroundImage", "linear-gradient(red, blue)");
    defaults.put("topBarTextColor", "#20282C");
    defaults.put("sideBarTextColor", "#FF0000");
    when(brandingService.getResolutionDefaults()).thenReturn(defaults);
    Map<String, String> light = new HashMap<>(night.getSettings().getShared());
    light.putAll(night.getSettings().getLight());
    // the Default Theme's configured dark value applies, night having no light value for it
    Map<String, String> dark = new HashMap<>(Map.of("topBarBackgroundColor", "#101010"));
    dark.putAll(night.getSettings().getDark());
    ResolvedTheme resolved = ThemeValueResolver.resolve(defaults, light, dark);
    when(themeService.resolve(night)).thenReturn(resolved);

    ThemeDescription description = service.getTheme(2L, USER);

    // Automatic exactly when the portal calculates a dark value of its own, rather than the light one or a set one
    description.dark().values().stream().flatMap(values -> values.keySet().stream()).filter(option -> !ThemeValueResolver.isTextKey(option)).forEach(option -> {
      boolean calculated = !dark.containsKey(option) && !resolved.getDark().get(option).equals(resolved.getLight().get(option));
      assertEquals(calculated, description.darkAutomatic().contains(option), option);
    });
    // a configured text default the calculator does not use is a chosen colour, kept as such by the portal
    assertTrue(description.lightAuto().contains("topBarTextColor"), description.lightAuto().toString());
    assertFalse(description.lightAuto().contains("sideBarTextColor"), description.lightAuto().toString());
    assertEquals("#FF0000", resolved.getLight().get("sideBarTextColor"));
  }

  @Test
  public void aValueSentBackAsReadStaysAutomatic() throws Exception {
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getDark().putAll(Map.of("primaryColor", "#5a7a99", "secondaryColor", "#999999"));
    when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(resolved);

    BrandingPublication publication = update(ThemePart.COLORS,
                                             ThemeVersion.DARK,
                                             Map.of("primaryColor", "#5A7A99", "secondaryColor", "#999999"),
                                             null);

    // the Automatic primary read back is not stored; the stored secondary stays stored
    assertEquals(Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"), publication.getThemes().get(0).getDark());
  }

  @Test
  public void aTextColorEqualToItsDefaultFollowsItWhateverAutoResolvesAsInTheDrawer() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("topBarTextColor", "#20282C"));
    // Auto resolves another color on this top bar: only the default decides
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getLight().put("topBarTextColor", "#E6E9EB");
    lenient().when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(resolved);

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.BOTH, Map.of("topBarTextColor", "#20282c"), null);

    ThemePublication theme = publication.getThemes().get(0);
    // the light value follows its default; the dark version, which stores the option, stores it
    assertEquals(Map.of("primaryColor", "#111111"), theme.getLight());
    assertEquals("#20282c", theme.getDark().get("topBarTextColor"));
  }

  @Test
  public void aLightTextColorEqualToItsCalculatedValueStaysAuto() throws Exception {
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getLight().put("topBarTextColor", "#E6E9EB");
    when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(resolved);

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarTextColor", "#e6e9eb"), null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aLightIconColorEqualToItsCalculatedValueIsStoredAsInTheDrawer() throws Exception {
    // the light drawer shows its default for an icon color, not its calculated value
    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarIconColor", "#e6e9eb"), null);

    assertEquals(Map.of("primaryColor", "#111111", "topBarIconColor", "#e6e9eb"), publication.getThemes().get(0).getLight());
    verify(themeService, never()).resolve(any(ThemePublication.class), any());
  }

  @Test
  public void aDarkValueEqualToTheLightOneFollowsItOutsideTheCalculatedColors() throws Exception {
    // the theme service calculates another dark value: the drawer still starts from the light one for this option
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getDark().put("appBackgroundColor", "#1E1E1E");
    lenient().when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(resolved);
    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS, ThemeVersion.BOTH, Map.of("appBackgroundColor", "#FAFAFA"), null);

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals("#FAFAFA", theme.getLight().get("appBackgroundColor"));
    assertFalse(theme.getDark().containsKey("appBackgroundColor"), theme.getDark().toString());
  }

  @Test
  public void aDarkValueEqualToTheConfiguredDarkOneFollowsIt() throws Exception {
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(Map.of("appBorderColor", "#DDDDDD")),
                                                                                 new HashMap<>(Map.of("appBorderColor", "#333333"))));

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS, ThemeVersion.DARK, Map.of("appBorderColor", "#333333"), null);

    assertFalse(publication.getThemes().get(0).getDark().containsKey("appBorderColor"));
  }

  @Test
  public void aNeutralValueOverNothingSetIsNotStored() throws Exception {
    night.getSettings().getLight().put("appBackgroundImageFile", "41");

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.LIGHT,
                                             Map.of("pageBackgroundRepeat", "no-repeat", "appBackgroundRepeat", "repeat"),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111", "appBackgroundImageFile", "41", "appBackgroundRepeat", "repeat"),
                 publication.getThemes().get(0).getLight());
  }

  @Test
  public void anUnsetValueOverNothingSetIsNotStored() throws Exception {
    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.LIGHT,
                                             Map.of("topBarBackgroundRepeat", "unset"),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aNeutralValueOverAnInitialStartingValueIsNotStored() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("topBarBackgroundRepeat", "initial"));

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.DARK,
                                             Map.of("topBarBackgroundRepeat", "no-repeat"),
                                             null);

    assertEquals(Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"), publication.getThemes().get(0).getDark());
  }

  @Test
  public void aNeutralValueOverAValueSetIsStored() throws Exception {
    night = theme(2, "Night", ThemeOrigin.UI, Map.of(), Map.of("topBarBackgroundRepeat", "repeat"), Map.of());
    when(themeService.getTheme(2)).thenReturn(night);

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.DARK,
                                             Map.of("topBarBackgroundRepeat", "no-repeat"),
                                             null);

    assertEquals(Map.of("topBarBackgroundRepeat", "no-repeat"), publication.getThemes().get(0).getDark());
  }

  @Test
  public void aNeutralValueOverABlankDefaultIsNotStored() throws Exception {
    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.LIGHT,
                                             Map.of("appBackgroundRepeat", "No-Repeat "),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void bothVersionsFollowTheDefaultThemesDarkValueWhenTheLightOneIsLeftOut() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("topBarBackgroundColor", "#FFFFFFFF"));
    answerWithThePortalsResolution(Map.of("topBarBackgroundColor", "#FFFFFFFF"), Map.of("topBarBackgroundColor", "#FFFFFF"));

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.BOTH,
                                             Map.of("topBarBackgroundColor", "#FFFFFF"),
                                             null);

    // the light value equals its default, so the light map lacks it and the dark one takes the Default Theme's dark value
    ThemePublication theme = publication.getThemes().get(0);
    assertFalse(theme.getLight().containsKey("topBarBackgroundColor"));
    assertFalse(theme.getDark().containsKey("topBarBackgroundColor"));
  }

  @Test
  public void aCallDecidesItsValuesWhateverTheOrderOfItsOptions() throws Exception {
    night = theme(2, "Night", ThemeOrigin.UI, Map.of(), Map.of("appBackgroundColor", "#FAFAFA"), Map.of());
    when(themeService.getTheme(2)).thenReturn(night);
    // a text color with a blank default is calculated Auto by the theme service
    answerWithThePortalsResolution(Map.of("appTextColor", ""));
    Map<String, String> textFirst = new LinkedHashMap<>();
    textFirst.put("appTextColor", "#20282C");
    textFirst.put("appBackgroundColor", "#FAFAFA");
    Map<String, String> backgroundFirst = new LinkedHashMap<>();
    backgroundFirst.put("appBackgroundColor", "#FAFAFA");
    backgroundFirst.put("appTextColor", "#20282C");

    Map<String, String> fromTextFirst = update(ThemePart.PAGE_AND_APPS, ThemeVersion.DARK, textFirst, null).getThemes()
                                                                                                         .get(0)
                                                                                                         .getDark();
    clearInvocations(themeService);
    Map<String, String> fromBackgroundFirst = update(ThemePart.PAGE_AND_APPS, ThemeVersion.DARK, backgroundFirst, null).getThemes()
                                                                                                                     .get(0)
                                                                                                                     .getDark();

    // the background follows the light one, Automatic dark, and the text is compared with its Auto value over it
    assertEquals(Map.of("appTextColor", "#20282C"), fromTextFirst);
    assertEquals(fromTextFirst, fromBackgroundFirst);
  }

  @Test
  public void aTextColorEqualToAChosenDefaultFollowsIt() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("sideBarTextColor", "#FF0000"));

    BrandingPublication publication = update(ThemePart.SIDEBARS, ThemeVersion.LIGHT, Map.of("sideBarTextColor", "#ff0000"), null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aTextColorEqualToTheThemesConfiguredValueFollowsIt() throws Exception {
    // a configured theme's text color is a chosen one, even when it is a neutral color
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(Map.of("topBarTextColor", "#20282C")),
                                                                                 new HashMap<>()));

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarTextColor", "#20282c"), null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aSharedResetRemovesItWhateverTheVersion() throws Exception {
    BrandingPublication publication = update(ThemePart.FONT, ThemeVersion.DARK, null, List.of("fontFamily"));

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(Map.of(), theme.getShared());
    assertEquals(Map.of("primaryColor", "#111111"), theme.getLight());
    assertEquals(Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"), theme.getDark());
  }

  @Test
  public void aStoredSharedValueSetToItsDefaultIsRemoved() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("fontFamily", "Inter"));

    BrandingPublication publication = update(ThemePart.FONT, ThemeVersion.DARK, Map.of("fontFamily", "Inter"), null);

    assertEquals(Map.of(), publication.getThemes().get(0).getShared());
  }

  @Test
  public void aSharedValueWithNoDefaultIsStoredWhateverItResolvesToAsInTheDrawer() throws Exception {
    ResolvedTheme resolved = new ResolvedTheme();
    resolved.getLight().put("topBarTextFontSize", "16px");
    lenient().when(themeService.resolve(any(ThemePublication.class), any())).thenReturn(resolved);

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarTextFontSize", "16px"), null);

    assertEquals(Map.of("fontFamily", "Lato", "topBarTextFontSize", "16px"), publication.getThemes().get(0).getShared());
  }

  @Test
  public void theFirstConfiguredValueIsTheDefaultEvenBlank() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("topBarTextFontSize", "16px"));
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(Map.of("topBarTextFontSize", "")),
                                                                                 new HashMap<>(),
                                                                                 new HashMap<>()));

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarTextFontSize", "16px"), null);

    assertEquals("16px", publication.getThemes().get(0).getShared().get("topBarTextFontSize"));
  }

  @Test
  public void aSharedValueEqualToTheThemesConfiguredValueFollowsIt() throws Exception {
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(Map.of("topBarTextFontSize", "14px")),
                                                                                 new HashMap<>(),
                                                                                 new HashMap<>()));

    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarTextFontSize", "14px"), null);

    assertEquals(Map.of("fontFamily", "Lato"), publication.getThemes().get(0).getShared());
  }

  @Test
  public void aStoredLightValueSetToItsDefaultIsRemoved() throws Exception {
    when(brandingService.getDefaultThemeStyle()).thenReturn(Map.of("primaryColor", "#3F8DBF"));

    BrandingPublication publication = update(ThemePart.COLORS, ThemeVersion.LIGHT, Map.of("primaryColor", "#3f8dbf"), null);

    assertEquals(Map.of(), publication.getThemes().get(0).getLight());
  }

  @Test
  public void anUnknownThemeIsNamedAsSuch() {
    assertEquals(ThemeAdministrationService.THEME_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class, () -> service.getTheme(99L, USER)).getMessage());
  }

  @Test
  public void aLightChangeLeavesTheDarkVersionAsStored() throws Exception {
    BrandingPublication publication = update(ThemePart.COLORS, ThemeVersion.LIGHT, Map.of("primaryColor", "#123456"), null);

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(VERSION, publication.getVersion());
    assertEquals(2L, theme.getId());
    assertEquals(Map.of("primaryColor", "#123456"), theme.getLight());
    // the untouched dark primary stays absent, so Automatic
    assertEquals(Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"), theme.getDark());
    assertEquals(Map.of("fontFamily", "Lato"), theme.getShared());
    assertNull(theme.getName());
    assertNull(publication.getThemeInUse());
    assertNull(publication.getBranding());
  }

  @Test
  public void aDarkChangeAndADarkResetLeaveTheLightVersionAsStored() throws Exception {
    BrandingPublication publication = update(ThemePart.COLORS,
                                             ThemeVersion.DARK,
                                             Map.of("primaryColor", "#123456"),
                                             List.of("secondaryColor"));

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(Map.of("primaryColor", "#111111"), theme.getLight());
    // the reset dark secondary is removed, so Automatic again
    assertEquals(Map.of("primaryColor", "#123456", "topBarTextColor", "#eeeeee"), theme.getDark());
  }

  @Test
  public void aDarkTextResetMakesItAutoAgain() throws Exception {
    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.DARK, null, List.of("topBarTextColor"));

    assertEquals(Map.of("secondaryColor", "#999999"), publication.getThemes().get(0).getDark());
  }

  @Test
  public void bothVersionsTakeTheSameValue() throws Exception {
    BrandingPublication publication = update(ThemePart.COLORS, ThemeVersion.BOTH, Map.of("secondaryColor", "#00ff00"), null);

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals("#00ff00", theme.getLight().get("secondaryColor"));
    assertEquals("#00ff00", theme.getDark().get("secondaryColor"));
  }

  @Test
  public void bothVersionsTakeAValueEqualToTheAutomaticDarkOneWhenTheLightOneMoves() throws Exception {
    answerWithThePortalsResolution(Map.of("drawerBackgroundColor", "#FFFFFF"));
    String automaticDark = themeService.resolve(new ThemePublication(), USER).getDark().get("drawerBackgroundColor");

    BrandingPublication publication = update(ThemePart.DRAWERS,
                                             ThemeVersion.BOTH,
                                             Map.of("drawerBackgroundColor", automaticDark),
                                             null);

    // the dark one would be calculated from the new light value: it is stored as asked
    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(automaticDark, theme.getLight().get("drawerBackgroundColor"));
    assertEquals(automaticDark, theme.getDark().get("drawerBackgroundColor"));
  }

  @Test
  public void aTextColorReadAsAutoIsStoredWhenTheSameCallMovesItsBackground() throws Exception {
    answerWithThePortalsResolution(Map.of("topBarBackgroundColor", "#FFFFFF", "topBarTextColor", "#20282C"));
    String autoText = themeService.resolve(new ThemePublication(), USER).getLight().get("topBarTextColor");

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.LIGHT,
                                             Map.of("topBarBackgroundColor", "#000000", "topBarTextColor", autoText),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111", "topBarBackgroundColor", "#000000", "topBarTextColor", autoText),
                 publication.getThemes().get(0).getLight());
  }

  @Test
  public void aTextColorEqualToItsAutoStaysAutoWhenTheSameCallResetsItsBackground() throws Exception {
    String autoText = autoTopBarTextOnTheDefaultBackground();

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.LIGHT,
                                             Map.of("topBarTextColor", autoText),
                                             List.of("topBarBackgroundColor"));

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aTextColorEqualToItsAutoStaysAutoWhenTheSameCallSetsItsBackgroundToItsDefault() throws Exception {
    String autoText = autoTopBarTextOnTheDefaultBackground();
    Map<String, String> defaultStyle = DECLARED.stream().collect(Collectors.toMap(Function.identity(), key -> ""));
    defaultStyle.put("topBarBackgroundColor", "#FFFFFF");
    when(brandingService.getDefaultThemeStyle()).thenReturn(defaultStyle);

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.LIGHT,
                                             Map.of("topBarBackgroundColor", "#FFFFFF", "topBarTextColor", autoText),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
  }

  @Test
  public void aDarkTextColorEqualToItsAutoStaysAutoWhenTheSameCallResetsItsDarkBackground() throws Exception {
    Map<String, String> defaults = Map.of("topBarBackgroundColor", "#FFFFFF", "topBarTextColor", "#20282C");
    night.setSettings(new ThemeSettings(new HashMap<>(Map.of("fontFamily", "Lato")),
                                        new HashMap<>(Map.of("primaryColor", "#111111")),
                                        new HashMap<>(Map.of("topBarBackgroundColor", "#FFFFFF"))));
    answerWithThePortalsResolution(defaults);
    String darkAuto = ThemeValueResolver.resolve(defaults, Map.of("primaryColor", "#111111"), Map.of())
                                        .getDark()
                                        .get("topBarTextColor");
    assertNotEquals(darkAuto, themeService.resolve(new ThemePublication(), USER).getDark().get("topBarTextColor"));

    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.DARK,
                                             Map.of("topBarTextColor", darkAuto),
                                             List.of("topBarBackgroundColor"));

    assertEquals(Map.of(), publication.getThemes().get(0).getDark());
  }

  @Test
  public void aDarkTextColorReadAsAutoStaysAutoInBothVersions() throws Exception {
    answerWithThePortalsResolution(Map.of("drawerBackgroundColor", "#FFFFFF", "drawerTextColor", "#20282C"));
    String darkAuto = themeService.resolve(new ThemePublication(), USER).getDark().get("drawerTextColor");

    BrandingPublication publication = update(ThemePart.DRAWERS, ThemeVersion.BOTH, Map.of("drawerTextColor", darkAuto), null);

    // nothing the dark Auto color is calculated from moves: it stays Auto in dark, and is chosen in light
    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(darkAuto, theme.getLight().get("drawerTextColor"));
    assertFalse(theme.getDark().containsKey("drawerTextColor"), theme.getDark().toString());
  }

  @Test
  public void aSharedSettingIsWrittenOnceWhateverTheVersion() throws Exception {
    BrandingPublication publication = update(ThemePart.TOPBAR,
                                             ThemeVersion.DARK,
                                             Map.of("topBarTextFontSize", "16px", "topBarSticky", "true"),
                                             null);

    ThemePublication theme = publication.getThemes().get(0);
    assertEquals(Map.of("fontFamily", "Lato", "topBarTextFontSize", "16px", "topBarSticky", "true"), theme.getShared());
    assertEquals(Map.of("primaryColor", "#111111"), theme.getLight());
    assertEquals(Map.of("secondaryColor", "#999999", "topBarTextColor", "#eeeeee"), theme.getDark());
  }

  @Test
  public void aNullOptionValueIsIgnored() throws Exception {
    Map<String, String> options = new HashMap<>();
    options.put("primaryColor", "#123456");
    // the dark version stores this one: a null keeps it, where a reset would remove it
    options.put("secondaryColor", null);

    BrandingPublication publication = update(ThemePart.COLORS, ThemeVersion.DARK, options, null);

    assertEquals(Map.of("primaryColor", "#123456", "secondaryColor", "#999999", "topBarTextColor", "#eeeeee"),
                 publication.getThemes().get(0).getDark());
  }

  @Test
  public void aBlankNameKeepsTheNameAndTheChangeIsPublished() throws Exception {
    BrandingPublication publication = update(ThemePart.COLORS, ThemeVersion.LIGHT, Map.of("primaryColor", "#123456"), null, " ", false);

    assertNull(publication.getThemes().get(0).getName());
    assertEquals("#123456", publication.getThemes().get(0).getLight().get("primaryColor"));
    assertEquals(ThemeAdministrationService.NOTHING_TO_CHANGE,
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateTheme(2L, null, null, null, null, "", false, USER)).getMessage());
  }

  @Test
  public void noneAndInitialAreNotStoredAsInTheDrawer() throws Exception {
    night.setSettings(new ThemeSettings(new HashMap<>(Map.of("fontFamily", "Lato")),
                                        new HashMap<>(Map.of("primaryColor",
                                                             "#111111",
                                                             "sideBarBackgroundImage",
                                                             "linear-gradient(90deg, #ffffff, #000000)",
                                                             "sideBarIconColor",
                                                             "#123456")),
                                        new HashMap<>(Map.of("sideBarBackgroundImage",
                                                             "linear-gradient(90deg, #000000, #ffffff)",
                                                             "sideBarIconColor",
                                                             "#654321"))));

    BrandingPublication publication = update(ThemePart.SIDEBARS,
                                             ThemeVersion.BOTH,
                                             Map.of("sideBarBackgroundImage", "none", "sideBarIconColor", "Initial"),
                                             null);

    assertEquals(Map.of("primaryColor", "#111111"), publication.getThemes().get(0).getLight());
    assertEquals(Map.of(), publication.getThemes().get(0).getDark());
  }

  @Test
  public void theBuiltInPageBackgroundIsNotStoredWhileNoOtherIsConfigured() throws Exception {
    night.setSettings(new ThemeSettings(new HashMap<>(),
                                        new HashMap<>(Map.of("pageBackgroundColor", "#FFFFFF")),
                                        new HashMap<>(Map.of("pageBackgroundColor", "#222222"))));

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.BOTH,
                                             Map.of("pageBackgroundColor", "#f0f0f0ff"),
                                             null);

    assertEquals(Map.of(), publication.getThemes().get(0).getLight());
    assertEquals(Map.of(), publication.getThemes().get(0).getDark());
  }

  @Test
  public void theBuiltInPageBackgroundIsStoredInTheVersionWhereAnotherIsConfigured() throws Exception {
    night.setSettings(new ThemeSettings(new HashMap<>(),
                                        new HashMap<>(Map.of("pageBackgroundColor", "#FFFFFF")),
                                        new HashMap<>(Map.of("pageBackgroundColor", "#222222"))));
    // the light version's configured page background is another color; the dark one's is the platform's, the built-in one
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(Map.of("pageBackgroundColor",
                                                                                                      "#FFFFFF")),
                                                                                 new HashMap<>()));
    Map<String, String> defaultStyle = DECLARED.stream().collect(Collectors.toMap(Function.identity(), key -> ""));
    defaultStyle.put("pageBackgroundColor", "#F0F0F0");
    when(brandingService.getDefaultThemeStyle()).thenReturn(defaultStyle);

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.BOTH,
                                             Map.of("pageBackgroundColor", "#F0F0F0"),
                                             null);

    assertEquals(Map.of("pageBackgroundColor", "#F0F0F0"), publication.getThemes().get(0).getLight());
    assertEquals(Map.of(), publication.getThemes().get(0).getDark());
  }

  @Test
  public void theBuiltInPageBackgroundIsStoredInTheDarkVersionWhereAnotherIsConfiguredThere() throws Exception {
    night.setSettings(new ThemeSettings(new HashMap<>(),
                                        new HashMap<>(),
                                        new HashMap<>(Map.of("pageBackgroundColor", "#222222"))));
    // the dark version's configured page background is another color; the platform's is the built-in one
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(),
                                                                                 new HashMap<>(Map.of("pageBackgroundColor",
                                                                                                      "#333333"))));
    Map<String, String> defaultStyle = DECLARED.stream().collect(Collectors.toMap(Function.identity(), key -> ""));
    defaultStyle.put("pageBackgroundColor", "#F0F0F0");
    when(brandingService.getDefaultThemeStyle()).thenReturn(defaultStyle);

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.DARK,
                                             Map.of("pageBackgroundColor", "#F0F0F0"),
                                             null);

    assertEquals(Map.of("pageBackgroundColor", "#F0F0F0"), publication.getThemes().get(0).getDark());
  }

  @Test
  public void aRenameAndTheThemeInUseNeedNoArea() throws Exception {
    BrandingPublication publication = update(null, ThemeVersion.LIGHT, null, null, "Midnight", true);

    assertEquals("Midnight", publication.getThemes().get(0).getName());
    assertEquals(2L, publication.getThemeInUse().getId());
  }

  @Test
  public void optionsOutsideTheAreaOrRefusedValuesAreRefusedBeforeAnyWrite() throws Exception {
    Map<Map<String, String>, String> refused = new HashMap<>();
    refused.put(Map.of("tertiaryColor", "#123456"), "tertiaryColor");
    refused.put(Map.of("topBarTextColor", "#123456"), "topBarTextColor");
    refused.put(Map.of("primaryColor", " "), "primaryColor");
    refused.put(Map.of("pageWidth", "50px"), "pageWidth");
    refused.put(Map.of("pageBackgroundColor", "#fff\" onload=\"x"), "pageBackgroundColor");
    refused.put(Map.of("pageBackgroundImage", "url(x)"), "pageBackgroundImage");
    refused.put(Map.of("appBackgroundImage", "URL(x)"), "appBackgroundImage");
    refused.put(Map.of("appBackgroundImage", "linear-gradient(red, url(x))"), "appBackgroundImage");
    refused.put(Map.of("appBackgroundImage", "linear-gradient(red, blue), linear-gradient(red, blue)"), "appBackgroundImage");
    for (Map.Entry<Map<String, String>, String> entry : refused.entrySet()) {
      ThemePart part = entry.getValue().startsWith("tertiary") || entry.getValue().startsWith("primary") ? ThemePart.COLORS
                                                                                                         : ThemePart.PAGE_AND_APPS;
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> service.updateTheme(2L,
                                                                                part,
                                                                                ThemeVersion.LIGHT,
                                                                                entry.getKey(),
                                                                                null,
                                                                                null,
                                                                                false,
                                                                                USER));
      assertEquals(ThemeAdministrationService.OPTIONS_NOT_ACCEPTED + ": " + entry.getValue(), refusal.getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void anOptionBothSetAndResetOrNothingAskedIsRefused() throws Exception {
    assertEquals(ThemeAdministrationService.RESET_NOT_ACCEPTED + ": primaryColor",
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateTheme(2L,
                                                        ThemePart.COLORS,
                                                        ThemeVersion.DARK,
                                                        Map.of("primaryColor", "#123456"),
                                                        List.of("primaryColor"),
                                                        null,
                                                        false,
                                                        USER)).getMessage());
    assertEquals(ThemeAdministrationService.NOTHING_TO_CHANGE,
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateTheme(2L, null, null, null, null, null, false, USER)).getMessage());
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void theThemeServiceRefusalsAreAnsweredWithTheToolsTexts() throws Exception {
    Map<Exception, String> answers = new HashMap<>();
    answers.put(new IllegalArgumentException(ThemeService.NAME_ALREADY_EXISTS_MESSAGE), ThemeAdministrationService.NAME_ALREADY_USED);
    answers.put(new IllegalArgumentException(ThemeService.NAME_MANDATORY_MESSAGE), ThemeAdministrationService.NAME_BLANK);
    answers.put(new IllegalArgumentException(ThemeService.NAME_TOO_LONG_MESSAGE), ThemeAdministrationService.NAME_TOO_LONG);
    answers.put(new IllegalArgumentException(ThemeValueValidator.INVALID_VALUE_MESSAGE + "primaryColor"),
                ThemeAdministrationService.OPTIONS_NOT_ACCEPTED + ": primaryColor");
    answers.put(new IllegalArgumentException(ThemeValueValidator.FORBIDDEN_VALUE_MESSAGE),
                ThemeAdministrationService.OPTIONS_NOT_ACCEPTED);
    answers.put(new IllegalStateException("database down"), ThemeAdministrationService.THEME_NOT_SAVED);
    for (Map.Entry<Exception, String> answer : answers.entrySet()) {
      doThrow(answer.getKey()).when(themeService).publish(any(), eq(USER));
      Exception refusal = assertThrows(Exception.class,
                                       () -> service.updateTheme(2L, null, null, null, null, "Night ", false, USER));
      assertEquals(answer.getValue(), refusal.getMessage());
    }
    doThrow(new IllegalArgumentException(ThemeService.DEFAULT_THEME_RENAME_MESSAGE)).when(themeService).publish(any(), eq(USER));
    assertEquals(ThemeAdministrationService.DEFAULT_THEME_RENAME,
                 assertThrows(IllegalAccessException.class,
                              () -> service.updateTheme(1L, null, null, null, null, "Mine", false, USER)).getMessage());
  }

  @Test
  public void aConflictIsPublishedOnceMoreFromAFreshRead() throws Exception {
    doThrow(new IllegalStateException(ThemeService.PUBLISH_CONFLICT_MESSAGE)).doReturn(VERSION + 1)
                                                                             .when(themeService)
                                                                             .publish(any(), eq(USER));

    service.updateTheme(2L, ThemePart.COLORS, ThemeVersion.DARK, Map.of("primaryColor", "#123456"), null, null, false, USER);

    verify(themeService, times(2)).publish(any(), eq(USER));
    verify(themeService, times(2)).getState();
  }

  @Test
  public void aSecondConflictIsReported() throws Exception {
    doThrow(new IllegalStateException(ThemeService.PUBLISH_CONFLICT_MESSAGE)).when(themeService).publish(any(), eq(USER));

    assertEquals(ThemeAdministrationService.THEMES_CHANGED,
                 assertThrows(IllegalStateException.class,
                              () -> service.updateTheme(2L, null, null, null, null, "Midnight", false, USER)).getMessage());
    verify(themeService, times(2)).publish(any(), eq(USER));
  }

  @Test
  public void createThemeStartsFromTheThemeInUseAndMakesItTheThemeInUse() throws Exception {
    Theme created = theme(3, "Day", ThemeOrigin.UI, Map.of(), Map.of(), Map.of());
    doReturn(VERSION + 1).when(themeService).publish(any(), eq(USER));
    when(themeService.getThemes()).thenReturn(List.of(defaultTheme, night, created));
    lenient().when(themeService.getConfiguredSettings(created)).thenReturn(null);

    ThemeDescription description = service.createTheme("day", null, true, USER);

    ArgumentCaptor<BrandingPublication> captor = ArgumentCaptor.forClass(BrandingPublication.class);
    verify(themeService).publish(captor.capture(), eq(USER));
    ThemePublication theme = captor.getValue().getThemes().get(0);
    assertNull(theme.getId());
    assertEquals(ThemeAdministrationService.NEW_THEME_CLIENT_ID, theme.getClientId());
    assertEquals("day", theme.getName());
    assertEquals(2L, theme.getStartFrom().getId());
    assertNull(theme.getShared());
    assertNull(theme.getLight());
    assertNull(theme.getDark());
    assertEquals(ThemeAdministrationService.NEW_THEME_CLIENT_ID, captor.getValue().getThemeInUse().getClientId());
    assertEquals(3, description.id());
  }

  @Test
  public void createThemeFromAnUnknownThemeWritesNothing() throws Exception {
    assertEquals(ThemeAdministrationService.THEME_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class, () -> service.createTheme("Day", 99L, false, USER)).getMessage());
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void updateBrandingPublishesTheUploadsAndTheRemovals() throws Exception {
    stageUpload("u1", null, UploadResource.UPLOADED_STATUS, "image/png");
    stageUpload("u2", USER, UploadResource.UPLOADED_STATUS, "image/svg+xml");
    doReturn(VERSION + 1).when(themeService).publish(any(), eq(USER));

    BrandingImagesDescription images = service.updateBranding("u1", null, " u2 ", null, List.of("dark_logo"), USER);

    ArgumentCaptor<BrandingPublication> captor = ArgumentCaptor.forClass(BrandingPublication.class);
    verify(themeService).publish(captor.capture(), eq(USER));
    BrandingPublication publication = captor.getValue();
    assertEquals("u1", publication.getBranding().getLogo().getUploadId());
    assertTrue(publication.getBranding().getDarkLogo().isRemove());
    assertEquals("u2", publication.getBranding().getFavicon().getUploadId());
    assertNull(publication.getBranding().getDarkFavicon());
    assertNull(publication.getBranding().getCompanyName());
    assertTrue(publication.getThemes().isEmpty());
    assertEquals(List.of("logo", "favicon"), images.updated());
    assertEquals(List.of("dark_logo"), images.removed());
    assertFalse(images.darkLogo());
  }

  @Test
  public void anotherUsersOrAnIncompleteUploadIsRefusedBeforeAnyWrite() throws Exception {
    stageUpload("theirs", "mary", UploadResource.UPLOADED_STATUS);
    stageUpload("partial", USER, UploadResource.UPLOADING_STATUS);
    for (String uploadId : List.of("theirs", "partial", "missing")) {
      assertEquals(String.format(ThemeAdministrationService.UPLOAD_NOT_ACCEPTED, "dark_favicon_upload_id"),
                   assertThrows(IllegalArgumentException.class,
                                () -> service.updateBranding(null, null, null, uploadId, null, USER)).getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void anOwnerlessUploadIsTakenOnlyAsAnImageUploadLayoutImageStages() throws Exception {
    stageUpload("pdf", null, UploadResource.UPLOADED_STATUS, "application/pdf");
    stageUpload("svg", null, UploadResource.UPLOADED_STATUS, "image/svg+xml");
    stageUpload("untyped", null, UploadResource.UPLOADED_STATUS, null);
    for (String uploadId : List.of("pdf", "svg", "untyped")) {
      assertEquals(String.format(ThemeAdministrationService.UPLOAD_NOT_ACCEPTED, "logo_upload_id"),
                   assertThrows(IllegalArgumentException.class,
                                () -> service.updateBranding(uploadId, null, null, null, null, USER)).getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void anImageBothUploadedAndRemovedOrUnknownIsRefused() throws Exception {
    assertEquals(ThemeAdministrationService.REMOVE_NOT_ACCEPTED + ": logo",
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateBranding("u1", null, null, null, List.of("logo"), USER)).getMessage());
    assertEquals(ThemeAdministrationService.REMOVE_NOT_ACCEPTED + ": banner",
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateBranding(null, null, null, null, List.of("banner"), USER)).getMessage());
    assertEquals(ThemeAdministrationService.NOTHING_TO_CHANGE,
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateBranding(null, " ", null, null, List.of(), USER)).getMessage());
    verifyNoInteractions(uploadService);
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aRefusedImageIsAnsweredWithItsReasonAndABrandingConflictIsNotRetried() throws Exception {
    stageUpload("u1", USER, UploadResource.UPLOADED_STATUS);
    doThrow(new IllegalArgumentException(BrandingImageValidator.FAVICON_NOT_SQUARE)).when(themeService).publish(any(), eq(USER));
    assertEquals(ThemeAdministrationService.FAVICON_NOT_SQUARE,
                 assertThrows(IllegalArgumentException.class,
                              () -> service.updateBranding(null, null, "u1", null, null, USER)).getMessage());

    doThrow(new IllegalStateException(ThemeService.PUBLISH_CONFLICT_MESSAGE)).when(themeService).publish(any(), eq(USER));
    assertEquals(ThemeAdministrationService.IMAGES_NOT_SAVED,
                 assertThrows(IllegalStateException.class,
                              () -> service.updateBranding(null, null, "u1", null, null, USER)).getMessage());
    verify(themeService, times(2)).publish(any(), eq(USER));
  }

  @Test
  public void aBorderSizeOrShadowWithoutABorderColorIsRefusedBeforeAnyWrite() throws Exception {
    for (String option : List.of("appBorderSize", "appBoxShadow")) {
      String value = "appBorderSize".equals(option) ? "2px" : "0px 2px 4px #00000033";
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> service.updateTheme(2L,
                                                                                ThemePart.PAGE_AND_APPS,
                                                                                ThemeVersion.LIGHT,
                                                                                Map.of(option, value),
                                                                                null,
                                                                                null,
                                                                                false,
                                                                                USER));
      assertEquals(String.format(ThemeAdministrationService.BORDER_WITHOUT_COLOR, option), refusal.getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aBorderSizeIsStoredWithTheBorderColorTheCallSetsOrTheVersionStores() throws Exception {
    BrandingPublication withColor = update(ThemePart.PAGE_AND_APPS,
                                           ThemeVersion.LIGHT,
                                           Map.of("appBorderSize", "2px", "appBorderColor", "#cccccc"),
                                           null);
    assertEquals("2px", withColor.getThemes().get(0).getShared().get("appBorderSize"));

    clearInvocations(themeService);
    night.getSettings().getLight().put("appBorderColor", "#cccccc");
    BrandingPublication withStoredColor = update(ThemePart.PAGE_AND_APPS, ThemeVersion.LIGHT, Map.of("appBorderSize", "3px"), null);
    assertEquals("3px", withStoredColor.getThemes().get(0).getShared().get("appBorderSize"));
  }

  @Test
  public void removingTheBorderColorOfAStoredBorderSizeIsRefusedBeforeAnyWrite() throws Exception {
    night.getSettings().getShared().put("appBorderSize", "2px");
    night.getSettings().getLight().put("appBorderColor", "#cccccc");
    List<Executable> calls = List.of(() -> service.updateTheme(2L,
                                                               ThemePart.PAGE_AND_APPS,
                                                               ThemeVersion.LIGHT,
                                                               null,
                                                               List.of("appBorderColor"),
                                                               null,
                                                               false,
                                                               USER),
                                     () -> service.updateTheme(2L,
                                                               ThemePart.PAGE_AND_APPS,
                                                               ThemeVersion.LIGHT,
                                                               Map.of("appBorderColor", "none"),
                                                               null,
                                                               null,
                                                               false,
                                                               USER));
    for (Executable call : calls) {
      assertEquals(String.format(ThemeAdministrationService.BORDER_WITHOUT_COLOR, "appBorderSize"),
                   assertThrows(IllegalArgumentException.class, call::run).getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void anEditBesideAStoredBorderSizeWithoutItsColorIsPublished() throws Exception {
    night.getSettings().getShared().put("appBorderSize", "2px");

    BrandingPublication publication = update(ThemePart.PAGE_AND_APPS,
                                             ThemeVersion.LIGHT,
                                             Map.of("appBackgroundColor", "#fafafa"),
                                             null);

    assertEquals("2px", publication.getThemes().get(0).getShared().get("appBorderSize"));
    assertEquals("#fafafa", publication.getThemes().get(0).getLight().get("appBackgroundColor"));
  }

  @Test
  public void removingTheLightBorderColorADarkShadowReadsIsRefusedBeforeAnyWrite() throws Exception {
    night.getSettings().getLight().put("appBorderColor", "#cccccc");
    night.getSettings().getDark().put("appBoxShadow", "0px 2px 4px #00000033");

    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> service.updateTheme(2L,
                                                                              ThemePart.PAGE_AND_APPS,
                                                                              ThemeVersion.LIGHT,
                                                                              null,
                                                                              List.of("appBorderColor"),
                                                                              null,
                                                                              false,
                                                                              USER));
    assertEquals(String.format(ThemeAdministrationService.BORDER_WITHOUT_COLOR, "appBoxShadow"), refusal.getMessage());
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aBlankConfiguredLightBorderColorHidesTheDefaultOneFromTheDarkVersion() throws Exception {
    Map<String, String> defaults = DECLARED.stream().collect(Collectors.toMap(Function.identity(), key -> ""));
    defaults.put("appBorderColor", "#cccccc");
    when(brandingService.getDefaultThemeStyle()).thenReturn(defaults);
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(Map.of("appBorderColor", "")),
                                                                                 new HashMap<>()));

    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> service.updateTheme(2L,
                                                                              ThemePart.PAGE_AND_APPS,
                                                                              ThemeVersion.DARK,
                                                                              Map.of("appBoxShadow", "0px 2px 4px #00000033"),
                                                                              null,
                                                                              null,
                                                                              false,
                                                                              USER));
    assertEquals(String.format(ThemeAdministrationService.BORDER_WITHOUT_COLOR, "appBoxShadow"), refusal.getMessage());
  }

  @Test
  public void aConfiguredBorderColorOrImageFileIsTheOneTheCheckReads() throws Exception {
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(),
                                                                                 new HashMap<>(Map.of("appBorderColor",
                                                                                                      "#cccccc",
                                                                                                      "sideBarBackgroundImageFile",
                                                                                                      "43")),
                                                                                 new HashMap<>()));

    BrandingPublication border = update(ThemePart.PAGE_AND_APPS, ThemeVersion.LIGHT, Map.of("appBorderSize", "2px"), null);
    assertEquals("2px", border.getThemes().get(0).getShared().get("appBorderSize"));

    clearInvocations(themeService);
    BrandingPublication size = update(ThemePart.SIDEBARS, ThemeVersion.LIGHT, Map.of("sideBarBackgroundSize", "cover"), null);
    assertEquals("cover", size.getThemes().get(0).getLight().get("sideBarBackgroundSize"));
  }

  @Test
  public void aBackgroundSizeWithoutAnImageFileIsRefusedInTheDarkVersionAndWithBoth() throws Exception {
    for (ThemeVersion version : List.of(ThemeVersion.DARK, ThemeVersion.BOTH)) {
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> service.updateTheme(2L,
                                                                                ThemePart.SIDEBARS,
                                                                                version,
                                                                                Map.of("sideBarBackgroundSize", "cover"),
                                                                                null,
                                                                                null,
                                                                                false,
                                                                                USER));
      assertEquals(String.format(ThemeAdministrationService.BACKGROUND_WITHOUT_IMAGE, "sideBarBackgroundSize"), refusal.getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aBackgroundSizeSetWithBothIsAcceptedOnALightImageFileAndStoredInTheLightVersionOnly() throws Exception {
    night.getSettings().getLight().put("sideBarBackgroundImageFile", "42");

    BrandingPublication publication = update(ThemePart.SIDEBARS, ThemeVersion.BOTH, Map.of("sideBarBackgroundSize", "cover"), null);

    assertEquals("cover", publication.getThemes().get(0).getLight().get("sideBarBackgroundSize"));
    assertFalse(publication.getThemes().get(0).getDark().containsKey("sideBarBackgroundSize"));
  }

  @Test
  public void aBackgroundSizePositionRepeatOrAttachmentWithoutAnImageFileIsRefusedBeforeAnyWrite() throws Exception {
    List<Map.Entry<ThemePart, Map<String, String>>> calls =
                                                          List.of(Map.entry(ThemePart.SIDEBARS,
                                                                            Map.of("sideBarBackgroundSize", "cover",
                                                                                   "sideBarBackgroundImage",
                                                                                   "linear-gradient(90deg, #ffffff, #000000)")),
                                                                  Map.entry(ThemePart.PAGE_AND_APPS,
                                                                            Map.of("pageBackgroundAttachment", "fixed")),
                                                                  Map.entry(ThemePart.TOPBAR,
                                                                            Map.of("topBarBackgroundPosition", "center")),
                                                                  Map.entry(ThemePart.DRAWERS,
                                                                            Map.of("drawerBackgroundRepeat", "repeat")));
    for (Map.Entry<ThemePart, Map<String, String>> call : calls) {
      String option = call.getValue().keySet().stream().filter(key -> !key.endsWith("BackgroundImage")).findFirst().orElseThrow();
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> service.updateTheme(2L,
                                                                                call.getKey(),
                                                                                ThemeVersion.LIGHT,
                                                                                call.getValue(),
                                                                                null,
                                                                                null,
                                                                                false,
                                                                                USER));
      assertEquals(String.format(ThemeAdministrationService.BACKGROUND_WITHOUT_IMAGE, option), refusal.getMessage());
    }
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aBackgroundSizeIsStoredWithTheImageFileItsVersionStores() throws Exception {
    night.getSettings().getLight().put("sideBarBackgroundImageFile", "42");

    BrandingPublication light = update(ThemePart.SIDEBARS, ThemeVersion.LIGHT, Map.of("sideBarBackgroundSize", "cover"), null);
    assertEquals("cover", light.getThemes().get(0).getLight().get("sideBarBackgroundSize"));

    // the dark version, which stores no image file of its own, shows the light one
    clearInvocations(themeService);
    BrandingPublication dark = update(ThemePart.SIDEBARS, ThemeVersion.DARK, Map.of("sideBarBackgroundSize", "contain"), null);
    assertEquals("contain", dark.getThemes().get(0).getDark().get("sideBarBackgroundSize"));
  }

  @Test
  public void aStickyTopBarTheConfigurationTurnsOnCannotBeTurnedOff() throws Exception {
    when(themeService.getConfiguredSettings(night)).thenReturn(new ThemeSettings(new HashMap<>(Map.of("topBarSticky", "true")),
                                                                                 new HashMap<>(),
                                                                                 new HashMap<>()));
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> service.updateTheme(2L,
                                                                              ThemePart.TOPBAR,
                                                                              ThemeVersion.LIGHT,
                                                                              Map.of("topBarSticky", "false"),
                                                                              null,
                                                                              null,
                                                                              false,
                                                                              USER));
    assertEquals(ThemeAdministrationService.STICKY_TOP_BAR_CONFIGURED, refusal.getMessage());
    verify(themeService, never()).publish(any(), any());
  }

  @Test
  public void aStickyTopBarNothingConfiguresCanBeTurnedOff() throws Exception {
    BrandingPublication publication = update(ThemePart.TOPBAR, ThemeVersion.LIGHT, Map.of("topBarSticky", "false"), null);
    assertEquals("false", publication.getThemes().get(0).getShared().get("topBarSticky"));
  }

  @Test
  public void aBrandingWriteWithNoUploadIsPublishedOnceMoreOnAConflict() throws Exception {
    doThrow(new IllegalStateException(ThemeService.PUBLISH_CONFLICT_MESSAGE)).doReturn(VERSION + 1)
                                                                             .when(themeService)
                                                                             .publish(any(), eq(USER));

    BrandingImagesDescription images = service.updateBranding(null, null, null, null, List.of("dark_logo"), USER);

    assertEquals(List.of("dark_logo"), images.removed());
    verify(themeService, times(2)).publish(any(), eq(USER));
  }

  @Test
  public void aBrandingWriteFailureIsAnsweredAsTheBrandings() throws Exception {
    doThrow(new IllegalStateException(ThemeService.PUBLISH_CONFLICT_MESSAGE)).when(themeService).publish(any(), eq(USER));
    assertEquals(ThemeAdministrationService.BRANDING_CHANGED,
                 assertThrows(IllegalStateException.class,
                              () -> service.updateBranding(null, null, null, null, List.of("logo"), USER)).getMessage());
    verify(themeService, times(2)).publish(any(), eq(USER));

    for (RuntimeException failure : List.of(new IllegalStateException("storage failed"),
                                            new IllegalArgumentException("unexpected refusal"))) {
      doThrow(failure).when(themeService).publish(any(), eq(USER));
      assertEquals(ThemeAdministrationService.BRANDING_NOT_SAVED,
                   assertThrows(IllegalStateException.class,
                                () -> service.updateBranding(null, null, null, null, List.of("logo"), USER)).getMessage());
    }
  }

  /**
   * Night stores a black top bar background; the defaults' is white
   *
   * @return the Auto text color on the default background, which differs from
   *         the one on the stored background
   */
  private String autoTopBarTextOnTheDefaultBackground() throws Exception {
    Map<String, String> defaults = Map.of("topBarBackgroundColor", "#FFFFFF", "topBarTextColor", "#20282C");
    night.setSettings(new ThemeSettings(new HashMap<>(Map.of("fontFamily", "Lato")),
                                        new HashMap<>(Map.of("primaryColor", "#111111", "topBarBackgroundColor", "#000000")),
                                        new HashMap<>()));
    answerWithThePortalsResolution(defaults);
    String autoText = ThemeValueResolver.resolve(defaults, Map.of("primaryColor", "#111111"), Map.of())
                                        .getLight()
                                        .get("topBarTextColor");
    assertNotEquals(autoText, themeService.resolve(new ThemePublication(), USER).getLight().get("topBarTextColor"));
    return autoText;
  }

  private void answerWithThePortalsResolution(Map<String, String> defaults) throws Exception {
    answerWithThePortalsResolution(defaults, Map.of());
  }

  private void answerWithThePortalsResolution(Map<String, String> defaults,
                                              Map<String, String> defaultThemeDark) throws Exception {
    when(themeService.resolve(any(ThemePublication.class), any())).thenAnswer(invocation -> {
      ThemePublication preview = invocation.getArgument(0);
      Map<String, String> light = merged(night.getSettings().getShared(), preview.getShared());
      light.putAll(merged(night.getSettings().getLight(), preview.getLight()));
      // as the theme service does, a variable missing from the light map takes the Default Theme's dark value
      Map<String, String> dark = new HashMap<>();
      defaultThemeDark.forEach((key, value) -> {
        if (!light.containsKey(key)) {
          dark.put(key, value);
        }
      });
      dark.putAll(merged(night.getSettings().getDark(), preview.getDark()));
      return ThemeValueResolver.resolve(defaults, light, dark);
    });
  }

  private static Map<String, String> merged(Map<String, String> stored, Map<String, String> submitted) {
    Map<String, String> values = new HashMap<>(stored);
    if (submitted != null) {
      submitted.forEach((key, value) -> {
        if (value == null) {
          values.remove(key);
        } else {
          values.put(key, value);
        }
      });
    }
    return values;
  }

  private BrandingPublication update(ThemePart part,
                                     ThemeVersion version,
                                     Map<String, String> options,
                                     List<String> reset) throws Exception {
    return update(part, version, options, reset, null, false);
  }

  private BrandingPublication update(ThemePart part, // NOSONAR the service's arguments
                                     ThemeVersion version,
                                     Map<String, String> options,
                                     List<String> reset,
                                     String name,
                                     boolean setInUse) throws Exception {
    doReturn(VERSION + 1).when(themeService).publish(any(), eq(USER));
    service.updateTheme(2L, part, version, options, reset, name, setInUse, USER);
    ArgumentCaptor<BrandingPublication> captor = ArgumentCaptor.forClass(BrandingPublication.class);
    verify(themeService).publish(captor.capture(), eq(USER));
    return captor.getValue();
  }

  private void stageUpload(String uploadId, String owner, int status) {
    stageUpload(uploadId, owner, status, "image/png");
  }

  private void stageUpload(String uploadId, String owner, int status, String mimeType) {
    UploadResource resource = mock(UploadResource.class);
    lenient().when(resource.getOwner()).thenReturn(owner);
    lenient().when(resource.getStatus()).thenReturn(status);
    lenient().when(resource.getMimeType()).thenReturn(mimeType);
    lenient().when(uploadService.getUploadResource(uploadId)).thenReturn(resource);
  }

  private static Theme theme(long id,
                             String name,
                             ThemeOrigin origin,
                             Map<String, String> shared,
                             Map<String, String> light,
                             Map<String, String> dark) {
    Theme theme = new Theme();
    theme.setId(id);
    theme.setName(name);
    theme.setOrigin(origin);
    theme.setSettings(new ThemeSettings(new HashMap<>(shared), new HashMap<>(light), new HashMap<>(dark)));
    return theme;
  }

  @FunctionalInterface
  private interface Executable {
    void run() throws Exception;
  }
}
