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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.branding.BrandingService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.upload.UploadResource;
import org.exoplatform.upload.UploadService;

import io.meeds.layout.constant.ThemeOptions;
import io.meeds.layout.constant.ThemePart;
import io.meeds.layout.constant.ThemeVersion;
import io.meeds.layout.model.BrandingImagesDescription;
import io.meeds.layout.model.ThemeDescription;
import io.meeds.layout.model.ThemeSummary;
import io.meeds.layout.model.ThemesDescription;
import io.meeds.layout.util.BrandingPageStyleValidator;
import io.meeds.portal.theme.constant.ThemeVariables;
import io.meeds.portal.theme.model.BrandingFilePublication;
import io.meeds.portal.theme.model.BrandingIdentityPublication;
import io.meeds.portal.theme.model.BrandingPublication;
import io.meeds.portal.theme.model.BrandingState;
import io.meeds.portal.theme.model.ResolvedTheme;
import io.meeds.portal.theme.model.Theme;
import io.meeds.portal.theme.model.ThemePublication;
import io.meeds.portal.theme.model.ThemeReference;
import io.meeds.portal.theme.model.ThemeSettings;
import io.meeds.portal.theme.service.ThemeService;
import io.meeds.portal.theme.service.ThemeValueValidator;
import io.meeds.portal.theme.storage.ThemeFileStorage;
import io.meeds.portal.theme.storage.ThemeStorage;
import io.meeds.portal.theme.util.BrandingImageValidator;
import io.meeds.portal.theme.util.ThemeColorCalculator;
import io.meeds.portal.theme.util.ThemeValueResolver;

/**
 * The Branding and Theme administration as the MCP tools use it: the themes
 * are read as the Theme Edition shows them, and written through the theme
 * service's publication, as the page's Apply does, applying at once to every
 * user. A write loads the stored theme and submits its stored values with
 * the change merged in, so that a value the call does not name keeps what
 * is stored: an Automatic or Auto one, which is not stored, is resolved
 * again from the values it depends on. Every method is for platform
 * administrators, checked before any read. The theme service's refusals
 * are answered with the fixed texts the agent reads; any other failure of
 * a write as the theme or the branding not saved, its own text staying in
 * the server log.
 */
@Service
public class ThemeAdministrationService {

  public static final String       ADMINISTRATORS_ONLY  = "not allowed: administrators only";

  public static final String       THEME_NOT_FOUND      = "does not exist: theme";

  public static final String       OPTIONS_NOT_ACCEPTED = "value is not accepted for options";

  public static final String       RESET_NOT_ACCEPTED   = "value is not accepted for reset";

  public static final String       NAME_NOT_ACCEPTED    = "value is not accepted for name";

  public static final String       NAME_BLANK           = NAME_NOT_ACCEPTED + ": blank";

  public static final String       NAME_TOO_LONG        = NAME_NOT_ACCEPTED + ": longer than 200 characters";

  public static final String       NAME_ALREADY_USED    = NAME_NOT_ACCEPTED + ": another theme has this name, whatever the case";

  public static final String       DEFAULT_THEME_RENAME = "not allowed: the Default Theme cannot be renamed";

  public static final String       NOTHING_TO_CHANGE    = "value is not accepted: nothing to change";

  public static final String       REMOVE_NOT_ACCEPTED  = "value is not accepted for remove";

  public static final String       UPLOAD_NOT_ACCEPTED  = "value is not accepted for %s: no complete upload of yours, "
      + "nor complete image from upload_layout_image, has this id";

  public static final String       IMAGE_NOT_ACCEPTED   = "value is not accepted for image";

  public static final String       IMAGE_TYPE_REFUSED   = IMAGE_NOT_ACCEPTED
      + ": a logo is a png, jpeg or svg file, a favicon a png, svg or ico file";

  public static final String       IMAGE_TOO_LARGE      = IMAGE_NOT_ACCEPTED + ": a logo weighs at most 1 MB, a favicon at most 10 KB";

  public static final String       FAVICON_NOT_SQUARE   = IMAGE_NOT_ACCEPTED + ": a favicon is square, at least 32 pixels wide";

  public static final String       SVG_UNSAFE           = IMAGE_NOT_ACCEPTED + ": the svg file holds content that is not allowed";

  public static final String       THEME_NOT_SAVED      = "could not be saved: theme";

  public static final String       THEMES_CHANGED       = "could not be saved: the themes changed meanwhile, read them again";

  public static final String       IMAGES_NOT_SAVED     = "could not be saved: the branding changed meanwhile, upload the images again";

  public static final String       BRANDING_NOT_SAVED   = "could not be saved: branding";

  public static final String       BRANDING_CHANGED     = "could not be saved: the branding changed meanwhile, try again";

  public static final String       LOGO                 = "logo";

  public static final String       DARK_LOGO            = "dark_logo";

  public static final String       FAVICON              = "favicon";

  public static final String       DARK_FAVICON         = "dark_favicon";

  public static final List<String> IMAGES               = List.of(LOGO, DARK_LOGO, FAVICON, DARK_FAVICON);

  /** The client id the publication gives the theme a call creates. */
  static final String              NEW_THEME_CLIENT_ID  = "mcp-new-theme";

  /**
   * The configured text defaults that still read as Auto: the default text
   * colors of the theme service's calculator, and the former grey.
   */
  private static final Set<String> DEFAULT_TEXT_COLORS  = Stream.of(ThemeColorCalculator.LIGHT_NEUTRAL,
                                                                    ThemeColorCalculator.LIGHT_GREY,
                                                                    ThemeColorCalculator.DARK_NEUTRAL,
                                                                    ThemeColorCalculator.DARK_GREY,
                                                                    "#707070")
                                                                .map(color -> color.toLowerCase(Locale.ROOT))
                                                                .collect(Collectors.toUnmodifiableSet());

  /** The values the Theme Edition's drawer never stores, whatever the option. */
  private static final Set<String> NEVER_STORED         = Set.of("none", "initial");

  /** The brand colors whose dark version is calculated from the light one. */
  private static final Set<String> BRAND_COLORS         = Set.of("primaryColor", "secondaryColor");

  /** A hex color in a gradient, as the theme service finds it to calculate its dark version. */
  private static final Pattern     HEX_COLOR            = Pattern.compile("#([0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4})\\b");

  private static final String      THEME_CODE           = "theme.";

  private static final String      BRANDING_CODE        = "branding.";

  private static final String      UPLOAD_CODE          = "branding.upload.";

  private static final Log         LOG                  = ExoLogger.getLogger(ThemeAdministrationService.class);

  @Autowired
  private ThemeService             themeService;

  @Autowired
  private BrandingService          brandingService;

  @Autowired
  private LayoutAclService         aclService;

  @Autowired
  private UploadService            uploadService;

  /**
   * @param  username               the acting user
   * @return                        every theme, and the modes offered
   * @throws IllegalAccessException when the user is not an administrator
   */
  public ThemesDescription getThemes(String username) throws IllegalAccessException {
    checkAdministrator(username);
    long themeInUseId = themeService.getThemeInUse().getId();
    List<ThemeSummary> themes = themeService.getThemes()
                                            .stream()
                                            .map(theme -> new ThemeSummary(theme.getId(),
                                                                           theme.getName(),
                                                                           theme.isDefaultTheme(),
                                                                           theme.getId() == themeInUseId,
                                                                           theme.isDeletable()))
                                            .toList();
    return new ThemesDescription(themes, themeService.getModesOffered().name().toLowerCase(Locale.ROOT));
  }

  /**
   * @param  themeId                 a theme id, null for the theme in use
   * @param  username                the acting user
   * @return                         the theme, by area and version
   * @throws IllegalAccessException  when the user is not an administrator
   * @throws ObjectNotFoundException when no theme has this id
   */
  public ThemeDescription getTheme(Long themeId, String username) throws IllegalAccessException, ObjectNotFoundException {
    checkAdministrator(username);
    return describe(themeOf(themeId));
  }

  /**
   * Adds a theme started from another one's whole look, as the Add Theme
   * drawer does, and makes it the theme in use when asked.
   *
   * @param  name                     the new theme's name, unique whatever
   *                                    the case
   * @param  startFromThemeId         the theme it starts from, null for the
   *                                    theme in use
   * @param  setInUse                 whether it becomes the theme in use
   * @param  username                 the acting user
   * @return                          the new theme
   * @throws IllegalAccessException   when the user is not an administrator
   * @throws ObjectNotFoundException  when the theme to start from does not
   *                                    exist
   * @throws IllegalArgumentException when the name is blank, too long or
   *                                    already used
   * @throws IllegalStateException    when the theme could not be saved
   */
  public ThemeDescription createTheme(String name,
                                      Long startFromThemeId,
                                      boolean setInUse,
                                      String username) throws IllegalAccessException, ObjectNotFoundException {
    checkAdministrator(username);
    long sourceId = themeOf(startFromThemeId).getId();
    publish(() -> new BrandingPublication(themeService.getState().getVersion(),
                                          null,
                                          List.of(new ThemePublication(null,
                                                                       NEW_THEME_CLIENT_ID,
                                                                       name,
                                                                       null,
                                                                       null,
                                                                       null,
                                                                       new ThemeReference(sourceId, null))),
                                          new ArrayList<>(),
                                          setInUse ? new ThemeReference(null, NEW_THEME_CLIENT_ID) : null,
                                          null),
            Write.THEME,
            username);
    String nameKey = ThemeStorage.nameKey(name);
    Theme created = themeService.getThemes()
                                .stream()
                                .filter(theme -> StringUtils.equals(nameKey, ThemeStorage.nameKey(theme.getName())))
                                .findFirst()
                                .orElseThrow(() -> new IllegalStateException(THEME_NOT_SAVED));
    return describe(created);
  }

  /**
   * Updates one area of a theme, as the Theme Edition's drawer does: the
   * named options are set and the reset ones removed in the light version,
   * the dark one or both; a setting both versions share is written once,
   * whatever the version. A reset value is removed from its version, which
   * then resolves it as the theme service does for a value never set
   * (Automatic, Auto, the light value, a configured value or a default).
   * Every other value keeps what is stored: an Automatic or Auto one,
   * which is not stored, is resolved again from the values it depends on.
   * A value set for an option the version does not store is left out when
   * the theme, the rest of the call applied, resolves that option to it
   * anyway: it keeps following what it is calculated from (Automatic, Auto,
   * the light value, a configured value or a default). As in the drawer, a
   * light or shared value equal to its default follows that default, and
   * none, initial and the built-in page background while no other page
   * background is configured are not stored; unlike the drawer, a text or
   * icon color equal to a platform default that reads as Auto is no default.
   * The theme may also be renamed, the Default Theme excepted, and made the
   * theme in use.
   *
   * @param  themeId                  a theme id, null for the theme in use
   * @param  part                     the area of the options, null when
   *                                    none is changed
   * @param  version                  the version the options apply to
   * @param  options                  the options to set, by name; a null
   *                                    value is ignored
   * @param  reset                    the options to remove
   * @param  name                     the new name, null or blank to keep
   *                                    it
   * @param  setInUse                 whether it becomes the theme in use
   * @param  username                 the acting user
   * @return                          the theme as stored after the update
   * @throws IllegalAccessException   when the user is not an administrator,
   *                                    or renames the Default Theme
   * @throws ObjectNotFoundException  when no theme has this id
   * @throws IllegalArgumentException when an option is not one of the area
   *                                    or its value is refused, when an
   *                                    option is both set and reset, when the
   *                                    name is too long or already used, or
   *                                    when nothing is asked
   * @throws IllegalStateException    when the theme could not be saved
   */
  public ThemeDescription updateTheme(Long themeId, // NOSONAR the tool's arguments
                                      ThemePart part,
                                      ThemeVersion version,
                                      Map<String, String> options,
                                      List<String> reset,
                                      String name,
                                      boolean setInUse,
                                      String username) throws IllegalAccessException, ObjectNotFoundException {
    checkAdministrator(username);
    Set<String> accepted = part == null ? Set.of() : acceptedOptions(part);
    Map<String, String> changes = acceptedChanges(options, accepted);
    Set<String> resets = acceptedResets(reset, accepted, changes.keySet());
    String newName = StringUtils.isBlank(name) ? null : name;
    if (changes.isEmpty() && resets.isEmpty() && newName == null && !setInUse) {
      throw new IllegalArgumentException(NOTHING_TO_CHANGE);
    }
    long id = themeOf(themeId).getId();
    ThemeVersion effectiveVersion = version == null ? ThemeVersion.LIGHT : version;
    publish(() -> {
      long stateVersion = themeService.getState().getVersion();
      Theme storedTheme = getStoredTheme(id);
      ThemeSettings stored = storedTheme.getSettings();
      Map<String, String> shared = new HashMap<>(stored.getShared());
      Map<String, String> light = new HashMap<>(stored.getLight());
      Map<String, String> dark = new HashMap<>(stored.getDark());
      Map<String, String> defaults = defaultsOf(storedTheme);
      String lightPageDefault = defaults.get(ThemeOptions.PAGE_BACKGROUND_COLOR);
      String darkPageDefault = darkPageBackgroundDefault(storedTheme);
      resets.forEach(option -> remove(option, effectiveVersion, shared, light, dark));
      Set<String> sharedUnstored = new HashSet<>();
      Set<String> lightUnstored = new HashSet<>();
      Set<String> darkUnstored = new HashSet<>();
      changes.forEach((option, value) -> {
        if (ThemeVariables.isShared(option)) {
          setChange(shared, stored.getShared(), option, value, defaults.get(option), lightPageDefault, sharedUnstored);
        } else {
          if (effectiveVersion.isLight()) {
            setChange(light, stored.getLight(), option, value, defaults.get(option), lightPageDefault, lightUnstored);
          }
          if (effectiveVersion.isDark()) {
            setChange(dark, stored.getDark(), option, value, null, darkPageDefault, darkUnstored);
          }
        }
      });
      // a value the version did not store is left out when the theme, the rest of the call applied, resolves it the same
      ThemeSettings edited = new ThemeSettings(shared, light, dark);
      leaveOutResolved(id, stored, edited, shared, sharedUnstored, false, username);
      leaveOutResolved(id, stored, edited, light, lightUnstored, false, username);
      leaveOutResolved(id, stored, edited, dark, darkUnstored, true, username);
      ThemePublication theme = new ThemePublication(id, null, newName, shared, light, dark, null);
      return new BrandingPublication(stateVersion,
                                     null,
                                     List.of(theme),
                                     new ArrayList<>(),
                                     setInUse ? new ThemeReference(id, null) : null,
                                     null);
    }, Write.THEME, username);
    return describe(getStoredTheme(id));
  }

  /**
   * Replaces or removes the logo and the favicon, light and dark, as the
   * Branding drawer does: an upload is checked by the theme service as the
   * drawer's is, by content (a logo png, jpeg or svg up to 1 MB, a favicon
   * png, svg or ico, square, at least 32 pixels, up to 10 KB). A removed
   * light image goes back to the configured one, a removed dark image falls
   * back to the light one.
   *
   * @param  logoUploadId             the upload of the light logo
   * @param  darkLogoUploadId         the upload of the dark logo
   * @param  faviconUploadId          the upload of the light favicon
   * @param  darkFaviconUploadId      the upload of the dark favicon
   * @param  remove                   the images to remove: logo, dark_logo,
   *                                    favicon, dark_favicon
   * @param  username                 the acting user
   * @return                          what changed, and whether dark images
   *                                    are set
   * @throws IllegalAccessException   when the user is not an administrator
   * @throws IllegalArgumentException when an upload is neither one of the
   *                                    user's own complete uploads nor a
   *                                    complete image upload with no owner,
   *                                    or its file is refused, when an image is both
   *                                    uploaded and removed, or when nothing
   *                                    is asked
   * @throws IllegalStateException    when the branding could not be saved
   */
  public BrandingImagesDescription updateBranding(String logoUploadId,
                                                  String darkLogoUploadId,
                                                  String faviconUploadId,
                                                  String darkFaviconUploadId,
                                                  List<String> remove,
                                                  String username) throws IllegalAccessException, ObjectNotFoundException {
    checkAdministrator(username);
    Map<String, String> uploads = new LinkedHashMap<>();
    putUpload(uploads, LOGO, logoUploadId);
    putUpload(uploads, DARK_LOGO, darkLogoUploadId);
    putUpload(uploads, FAVICON, faviconUploadId);
    putUpload(uploads, DARK_FAVICON, darkFaviconUploadId);
    Set<String> removed = new LinkedHashSet<>();
    if (remove != null) {
      remove.forEach(image -> {
        if (!IMAGES.contains(image) || uploads.containsKey(image)) {
          throw new IllegalArgumentException(REMOVE_NOT_ACCEPTED + ": " + image);
        }
        removed.add(image);
      });
    }
    if (uploads.isEmpty() && removed.isEmpty()) {
      throw new IllegalArgumentException(NOTHING_TO_CHANGE);
    }
    uploads.forEach((image, uploadId) -> checkUpload(image, uploadId, username));
    BrandingIdentityPublication identity = new BrandingIdentityPublication(null,
                                                                           file(LOGO, uploads, removed),
                                                                           file(DARK_LOGO, uploads, removed),
                                                                           file(FAVICON, uploads, removed),
                                                                           file(DARK_FAVICON, uploads, removed));
    publish(() -> new BrandingPublication(themeService.getState().getVersion(),
                                          identity,
                                          new ArrayList<>(),
                                          new ArrayList<>(),
                                          null,
                                          null),
            uploads.isEmpty() ? Write.BRANDING : Write.BRANDING_UPLOADS,
            username);
    BrandingState state = themeService.getState();
    return new BrandingImagesDescription(List.copyOf(uploads.keySet()),
                                         List.copyOf(removed),
                                         state.getDarkLogoFileId() != null,
                                         state.getDarkFaviconFileId() != null);
  }

  /**
   * @param  part the area
   * @return      the area's options the platform declares
   */
  Set<String> acceptedOptions(ThemePart part) {
    return acceptedOptions(part, declaredVariables());
  }

  private Set<String> declaredVariables() {
    Set<String> declared = new HashSet<>(brandingService.getDefaultThemeStyle().keySet());
    declared.addAll(ThemeVariables.PAGE_VARIABLES);
    return declared;
  }

  private static Set<String> acceptedOptions(ThemePart part, Set<String> declared) {
    return part.getThemeOptions()
               .stream()
               .filter(declared::contains)
               .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  private ThemeDescription describe(Theme theme) throws ObjectNotFoundException {
    long themeInUseId = themeService.getThemeInUse().getId();
    ResolvedTheme resolved = themeService.resolve(theme);
    Map<String, String> defaults = brandingService.getResolutionDefaults();
    Map<String, String> lightSet = lightSet(theme);
    Set<String> darkSet = darkSet(theme, lightSet);
    Map<String, Map<String, String>> shared = new TreeMap<>();
    Map<String, Map<String, String>> light = new TreeMap<>();
    Map<String, Map<String, String>> dark = new TreeMap<>();
    Set<String> lightAuto = new LinkedHashSet<>();
    Set<String> darkAuto = new LinkedHashSet<>();
    Set<String> darkAutomatic = new LinkedHashSet<>();
    Set<String> declared = declaredVariables();
    for (ThemePart part : ThemePart.values()) {
      for (String option : acceptedOptions(part, declared)) {
        if (ThemeVariables.isShared(option)) {
          put(shared, part, option, resolved.getLight().get(option));
        } else {
          put(light, part, option, resolved.getLight().get(option));
          put(dark, part, option, resolved.getDark().get(option));
          if (ThemeValueResolver.isTextKey(option)) {
            if (!lightSet.containsKey(option) && !isChosenDefault(defaults.get(option))) {
              lightAuto.add(option);
            }
            if (!darkSet.contains(option)) {
              darkAuto.add(option);
            }
          } else if (!darkSet.contains(option) && isAutomaticDark(option, resolved.getLight().get(option))) {
            darkAutomatic.add(option);
          }
        }
      }
    }
    return new ThemeDescription(theme.getId(),
                                theme.getName(),
                                theme.isDefaultTheme(),
                                theme.getId() == themeInUseId,
                                theme.isDeletable(),
                                shared,
                                light,
                                dark,
                                List.copyOf(lightAuto),
                                List.copyOf(darkAuto),
                                List.copyOf(darkAutomatic));
  }

  /**
   * The light values set, as the theme service resolves them: configured,
   * then stored, shared settings included
   */
  private Map<String, String> lightSet(Theme theme) {
    Map<String, String> values = new HashMap<>();
    ThemeSettings configured = themeService.getConfiguredSettings(theme);
    if (configured != null) {
      values.putAll(configured.getShared());
      values.remove(ThemeService.CONFIG_NAME_KEY);
      values.putAll(configured.getLight());
    }
    values.putAll(theme.getSettings().getShared());
    values.putAll(theme.getSettings().getLight());
    values.values().removeIf(Objects::isNull);
    return values;
  }

  /**
   * The dark values set, as the theme service resolves them: for another
   * theme than the Default Theme, the Default Theme's configured dark value
   * of each variable it leaves at the Default Theme's light value, then the
   * configured dark values, then the stored ones
   */
  private Set<String> darkSet(Theme theme, Map<String, String> lightSet) throws ObjectNotFoundException {
    Map<String, String> values = new HashMap<>();
    if (!theme.isDefaultTheme()) {
      Theme defaultTheme = themeService.getTheme(ThemeService.DEFAULT_THEME_ID);
      themeService.getConfiguredSettings(defaultTheme).getDark().forEach((key, value) -> {
        if (!lightSet.containsKey(key)) {
          values.put(key, value);
        }
      });
    }
    ThemeSettings configured = themeService.getConfiguredSettings(theme);
    if (configured != null) {
      values.putAll(configured.getDark());
    }
    values.putAll(theme.getSettings().getDark());
    values.values().removeIf(Objects::isNull);
    return values.keySet();
  }

  /**
   * The dark values the theme service calculates from the light ones when no
   * dark value is set: the brand colors, the backgrounds and borders of a hex
   * light color, and the gradients holding a hex color. Any other dark value
   * is the light one.
   */
  private static boolean isAutomaticDark(String option, String lightValue) {
    if (StringUtils.isBlank(lightValue)) {
      return false;
    } else if (ThemeVariables.isImageKey(option)) {
      return HEX_COLOR.matcher(lightValue).find();
    } else {
      return (BRAND_COLORS.contains(option) || option.endsWith("BackgroundColor") || option.endsWith("BorderColor"))
             && ThemeColorCalculator.isHexColor(lightValue);
    }
  }

  private static boolean isChosenDefault(String value) {
    return StringUtils.isNotBlank(value) && !DEFAULT_TEXT_COLORS.contains(value.trim().toLowerCase(Locale.ROOT));
  }

  private static void put(Map<String, Map<String, String>> values, ThemePart part, String option, String value) {
    if (StringUtils.isNotBlank(value)) {
      values.computeIfAbsent(part.getValue(), key -> new TreeMap<>()).put(option, value);
    }
  }

  private static void remove(String option,
                             ThemeVersion version,
                             Map<String, String> shared,
                             Map<String, String> light,
                             Map<String, String> dark) {
    if (ThemeVariables.isShared(option)) {
      shared.remove(option);
    } else {
      if (version.isLight()) {
        light.remove(option);
      }
      if (version.isDark()) {
        dark.remove(option);
      }
    }
  }

  /**
   * The defaults a light or shared value follows when it is not stored, as
   * the Theme Edition's drawer reads them: the theme's configured shared
   * values, then its configured light ones, then the platform's default
   * style, a blank value being no default. Unlike the drawer, a platform
   * default text or icon color that reads as Auto is no default here: Auto
   * may resolve to another color than that default, so a value equal to it
   * is kept, unless the version does not store the option and the theme,
   * the rest of the call applied, resolves it to that color anyway.
   */
  private Map<String, String> defaultsOf(Theme theme) {
    Map<String, String> defaults = new HashMap<>(brandingService.getDefaultThemeStyle());
    defaults.entrySet()
            .removeIf(entry -> StringUtils.isBlank(entry.getValue())
                               || (ThemeValueResolver.isTextKey(entry.getKey()) && !isChosenDefault(entry.getValue())));
    ThemeSettings configured = themeService.getConfiguredSettings(theme);
    if (configured != null) {
      defaults.putAll(configured.getLight());
      defaults.putAll(configured.getShared());
      defaults.remove(ThemeService.CONFIG_NAME_KEY);
      defaults.values().removeIf(StringUtils::isBlank);
    }
    return defaults;
  }

  /**
   * Sets a value as the Theme Edition's drawer stores it: a value the drawer
   * never stores, or a light or shared value equal to its default, is
   * removed, so that it follows what the theme resolves without it; any
   * other is put, and named among the unstored ones when the version did not
   * store the option.
   */
  private static void setChange(Map<String, String> values, // NOSONAR the drawer's inputs
                                Map<String, String> storedValues,
                                String option,
                                String value,
                                String defaultValue,
                                String pageBackgroundDefault,
                                Set<String> unstored) {
    if (isNeverStored(option, value, pageBackgroundDefault) || defaultValue != null && sameValue(value, defaultValue)) {
      values.remove(option);
    } else {
      values.put(option, value);
      if (!storedValues.containsKey(option)) {
        unstored.add(option);
      }
    }
  }

  /**
   * Leaves out each value the version did not store that the theme, the rest
   * of the call applied, resolves the same without it, so that it keeps
   * following what it is calculated from: a background, or the light value,
   * the same call moves is taken into account.
   */
  private void leaveOutResolved(long id,
                                ThemeSettings stored,
                                ThemeSettings edited,
                                Map<String, String> values,
                                Set<String> unstored,
                                boolean darkVersion,
                                String username) throws IllegalAccessException, ObjectNotFoundException {
    for (String option : unstored) {
      String value = values.remove(option);
      ThemePublication preview = new ThemePublication(id,
                                                      null,
                                                      null,
                                                      previewOf(edited.getShared(), stored.getShared()),
                                                      previewOf(edited.getLight(), stored.getLight()),
                                                      previewOf(edited.getDark(), stored.getDark()),
                                                      null);
      ResolvedTheme resolved = themeService.resolve(preview, username);
      String resolvedValue = (darkVersion ? resolved.getDark() : resolved.getLight()).get(option);
      if (!sameValue(value, resolvedValue)) {
        values.put(option, value);
      }
    }
  }

  /**
   * The map a preview submits over the stored one: the edited values, and a
   * null for each stored key the edit removed
   */
  private static Map<String, String> previewOf(Map<String, String> edited, Map<String, String> stored) {
    Map<String, String> preview = new HashMap<>(edited);
    stored.keySet().forEach(key -> {
      if (!edited.containsKey(key)) {
        preview.put(key, null);
      }
    });
    return preview;
  }

  /**
   * A value the Theme Edition's drawer never stores: none, initial, and the
   * built-in page background while no other page background is configured
   */
  private static boolean isNeverStored(String option, String value, String pageBackgroundDefault) {
    return NEVER_STORED.contains(value.trim().toLowerCase(Locale.ROOT))
           || ThemeOptions.PAGE_BACKGROUND_COLOR.equals(option)
              && ThemeColorCalculator.sameColor(value, ThemeColorCalculator.LIGHT_PAGE_BACKGROUND)
              && (pageBackgroundDefault == null
                  || ThemeColorCalculator.sameColor(pageBackgroundDefault, ThemeColorCalculator.LIGHT_PAGE_BACKGROUND));
  }

  /**
   * @param  theme a theme
   * @return       the page background its dark version defaults to, as the
   *               drawer reads it: the configured one, else the platform's,
   *               null when none is set
   */
  private String darkPageBackgroundDefault(Theme theme) {
    ThemeSettings configured = themeService.getConfiguredSettings(theme);
    String configuredDark = configured == null || configured.getDark() == null ? null
                                                                                 : configured.getDark()
                                                                                             .get(ThemeOptions.PAGE_BACKGROUND_COLOR);
    return StringUtils.isNotBlank(configuredDark) ? configuredDark
                                                  : StringUtils.trimToNull(brandingService.getDefaultThemeStyle()
                                                                                          .get(ThemeOptions.PAGE_BACKGROUND_COLOR));
  }

  private static boolean sameValue(String value, String other) {
    return other != null && (value.trim().equalsIgnoreCase(other.trim()) || ThemeColorCalculator.sameColor(value, other));
  }

  private Theme themeOf(Long themeId) throws ObjectNotFoundException {
    return themeId == null ? themeService.getThemeInUse() : getStoredTheme(themeId);
  }

  private Theme getStoredTheme(long themeId) throws ObjectNotFoundException {
    try {
      return themeService.getTheme(themeId);
    } catch (ObjectNotFoundException e) {
      throw new ObjectNotFoundException(THEME_NOT_FOUND);
    }
  }

  private void checkAdministrator(String username) throws IllegalAccessException {
    if (!aclService.isAdministrator(username)) {
      throw new IllegalAccessException(ADMINISTRATORS_ONLY);
    }
  }

  /**
   * An upload a call names is one the user may consume, complete: staged by
   * them, of any type, or by no one, of an image type upload_layout_image
   * stages, as layout's other consuming calls require; its content is checked
   * by the theme service
   */
  private void checkUpload(String image, String uploadId, String username) {
    UploadResource resource = uploadService.getUploadResource(uploadId);
    if (resource == null
        || resource.getStatus() != UploadResource.UPLOADED_STATUS
        || (resource.getOwner() == null ? resource.getMimeType() == null
                                          || !LayoutImageService.IMAGE_TYPES.contains(resource.getMimeType())
                                        : !resource.getOwner().equals(username))) {
      throw new IllegalArgumentException(String.format(UPLOAD_NOT_ACCEPTED, image + "_upload_id"));
    }
  }

  private static void putUpload(Map<String, String> uploads, String image, String uploadId) {
    if (StringUtils.isNotBlank(uploadId)) {
      uploads.put(image, uploadId.trim());
    }
  }

  private static BrandingFilePublication file(String image, Map<String, String> uploads, Set<String> removed) {
    if (uploads.containsKey(image)) {
      return new BrandingFilePublication(uploads.get(image), false);
    } else if (removed.contains(image)) {
      return new BrandingFilePublication(null, true);
    } else {
      return null;
    }
  }

  /**
   * What a publication writes: whether it is published once more on a
   * conflict, and what its failures are answered
   */
  private enum Write {
    /** A theme write. */
    THEME(true, THEME_NOT_SAVED, THEMES_CHANGED),
    /** A branding write that only removes images. */
    BRANDING(true, BRANDING_NOT_SAVED, BRANDING_CHANGED),
    /** A branding write with uploads, which the theme service removes on a conflict. */
    BRANDING_UPLOADS(false, BRANDING_NOT_SAVED, IMAGES_NOT_SAVED);

    private final boolean retried;

    private final String  notSaved;

    private final String  changed;

    Write(boolean retried, String notSaved, String changed) {
      this.retried = retried;
      this.notSaved = notSaved;
      this.changed = changed;
    }
  }

  /**
   * Publishes what the builder makes from the state it reads; a publication
   * that meets a state changed since that read is built and published once
   * more, unless it carries uploads, which the theme service removes on a
   * conflict.
   */
  private void publish(Callable<BrandingPublication> builder, Write write, String username) throws IllegalAccessException,
                                                                                            ObjectNotFoundException {
    for (int attempt = 1;; attempt++) {
      try {
        themeService.publish(build(builder, write), username);
        return;
      } catch (ObjectNotFoundException e) {
        throw new ObjectNotFoundException(THEME_NOT_FOUND);
      } catch (IllegalArgumentException e) {
        throw refusal(e, write, username);
      } catch (IllegalAccessException e) {
        throw new IllegalAccessException(ADMINISTRATORS_ONLY);
      } catch (RuntimeException e) {
        if (!isConflict(e)) {
          LOG.warn("Branding or theme could not be saved by {}", username, e);
          throw new IllegalStateException(write.notSaved);
        } else if (!write.retried || attempt > 1) {
          LOG.debug("Branding or themes changed meanwhile for {}", username, e);
          throw new IllegalStateException(write.changed);
        }
      }
    }
  }

  /**
   * A publication built on a state another one changed meanwhile: the theme
   * service refuses it with its conflict message
   */
  private static boolean isConflict(RuntimeException e) {
    return e instanceof IllegalStateException && ThemeService.PUBLISH_CONFLICT_MESSAGE.equals(e.getMessage());
  }

  private static BrandingPublication build(Callable<BrandingPublication> builder, Write write) throws ObjectNotFoundException {
    try {
      return builder.call();
    } catch (ObjectNotFoundException | RuntimeException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException(write.notSaved, e);
    }
  }

  private static RuntimeException refusal(IllegalArgumentException e, Write write, String username) throws IllegalAccessException {
    String code = StringUtils.defaultString(e.getMessage());
    LOG.debug("Theme change refused to {}", username, e);
    if (ThemeService.DEFAULT_THEME_RENAME_MESSAGE.equals(code)) {
      throw new IllegalAccessException(DEFAULT_THEME_RENAME);
    }
    String message = switch (code) {
      case ThemeService.NAME_ALREADY_EXISTS_MESSAGE -> NAME_ALREADY_USED;
      case ThemeService.NAME_MANDATORY_MESSAGE -> NAME_BLANK;
      case ThemeService.NAME_TOO_LONG_MESSAGE -> NAME_TOO_LONG;
      case BrandingImageValidator.TYPE_REFUSED -> IMAGE_TYPE_REFUSED;
      case BrandingImageValidator.TOO_LARGE -> IMAGE_TOO_LARGE;
      case BrandingImageValidator.FAVICON_NOT_SQUARE -> FAVICON_NOT_SQUARE;
      case BrandingImageValidator.SVG_UNSAFE -> SVG_UNSAFE;
      case ThemeFileStorage.UPLOAD_NOT_FOUND -> IMAGE_NOT_ACCEPTED + ": upload not found";
      case ThemeValueValidator.FONT_UNSUPPORTED_MESSAGE -> OPTIONS_NOT_ACCEPTED + ": " + ThemeVariables.FONT_FAMILY;
      default -> null;
    };
    if (message != null) {
      return new IllegalArgumentException(message);
    } else if (code.startsWith(ThemeValueValidator.INVALID_VALUE_MESSAGE)) {
      return new IllegalArgumentException(OPTIONS_NOT_ACCEPTED + ": " + code.substring(ThemeValueValidator.INVALID_VALUE_MESSAGE.length()));
    } else if (code.startsWith(ThemeValueValidator.UNKNOWN_KEY_MESSAGE)) {
      return new IllegalArgumentException(OPTIONS_NOT_ACCEPTED + ": " + code.substring(ThemeValueValidator.UNKNOWN_KEY_MESSAGE.length()));
    } else if (code.startsWith(UPLOAD_CODE)) {
      return new IllegalArgumentException(IMAGE_NOT_ACCEPTED);
    } else if (code.startsWith(BRANDING_CODE) || code.startsWith(THEME_CODE)) {
      return new IllegalArgumentException(OPTIONS_NOT_ACCEPTED);
    }
    LOG.warn("Branding or theme could not be saved by {}", username, e);
    return new IllegalStateException(write.notSaved);
  }

  private static Map<String, String> acceptedChanges(Map<String, String> options, Set<String> accepted) {
    Map<String, String> changes = new LinkedHashMap<>();
    if (options != null) {
      options.forEach((option, value) -> {
        if (value != null) {
          if (!accepted.contains(option) || StringUtils.isBlank(value)
              || (ThemeOptions.PAGE_OPTIONS.contains(option) && !BrandingPageStyleValidator.isAccepted(option, value))
              || (option.endsWith(ThemeOptions.BACKGROUND_IMAGE_SUFFIX) && !BrandingPageStyleValidator.isAcceptedEffect(value))) {
            throw new IllegalArgumentException(OPTIONS_NOT_ACCEPTED + ": " + option);
          }
          changes.put(option, value);
        }
      });
    }
    return changes;
  }

  private static Set<String> acceptedResets(List<String> reset, Set<String> accepted, Set<String> changed) {
    Set<String> resets = new LinkedHashSet<>();
    if (reset != null) {
      reset.forEach(option -> {
        if (!accepted.contains(option) || changed.contains(option)) {
          throw new IllegalArgumentException(RESET_NOT_ACCEPTED + ": " + option);
        }
        resets.add(option);
      });
    }
    return resets;
  }
}
