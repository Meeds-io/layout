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
import java.util.Comparator;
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

import org.apache.commons.lang3.ObjectUtils;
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
import io.meeds.layout.constant.ThemeWrite;
import io.meeds.layout.model.BrandingImagesDescription;
import io.meeds.layout.model.ThemeDescription;
import io.meeds.layout.model.ThemeDrawerInputs;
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

  public static final String       BORDER_WITHOUT_COLOR = OPTIONS_NOT_ACCEPTED
      + ": %s: a border size or shadow must be set with its color, appBorderColor";

  public static final String       BACKGROUND_WITHOUT_IMAGE = OPTIONS_NOT_ACCEPTED
      + ": %s: a background size, position, repeat or attachment must be set with a background image, "
      + "which is uploaded in the Theme Edition (a gradient is not one)";

  public static final String       STICKY_TOP_BAR_CONFIGURED = OPTIONS_NOT_ACCEPTED
      + ": topBarSticky: the sticky top bar is set by the configuration and can't be turned off";

  public static final String       REMOVE_NOT_ACCEPTED  = "value is not accepted for remove";

  public static final String       UPLOAD_NOT_ACCEPTED  = "value is not accepted for %s: no complete upload of yours, "
      + "nor complete image from upload_layout_image, has this id";

  public static final String       IMAGE_NOT_ACCEPTED   = "value is not accepted for image";

  public static final String       IMAGE_TYPE_REFUSED   = IMAGE_NOT_ACCEPTED
      + ": a logo is a png, jpeg or svg file, a favicon a png, svg or ico file";

  public static final String       IMAGE_TOO_LARGE      = IMAGE_NOT_ACCEPTED + ": a logo weighs at most 1 MB, a favicon at most 10 KB";

  public static final String       FAVICON_NOT_SQUARE   = IMAGE_NOT_ACCEPTED + ": a favicon is square, at least 32 pixels wide";

  public static final String       SVG_UNSAFE           = IMAGE_NOT_ACCEPTED + ": the svg file holds content that is not allowed";

  public static final String       THEME_NOT_SAVED      = ThemeWrite.THEME.getNotSaved();

  public static final String       THEMES_CHANGED       = ThemeWrite.THEME.getChanged();

  public static final String       IMAGES_NOT_SAVED     = ThemeWrite.BRANDING_UPLOADS.getChanged();

  public static final String       BRANDING_NOT_SAVED   = ThemeWrite.BRANDING.getNotSaved();

  public static final String       BRANDING_CHANGED     = ThemeWrite.BRANDING.getChanged();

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

  /** The values a drawer writes for a setting nobody set. */
  private static final Set<String> NEUTRAL_VALUES       = Set.of("unset", "no-repeat");

  private static final String      APP_BORDER_COLOR     = "appBorderColor";

  /** The border settings the Theme Edition saves only with a border color */
  private static final Set<String> BORDER_COMPANIONS    = Set.of("appBorderSize", "appBoxShadow");

  /** The colors a drawer shows with their calculated value. */
  private static final Set<String> DISPLAYED_COLORS     = Set.of("primaryColor",
                                                                 "secondaryColor",
                                                                 "pageBackgroundColor",
                                                                 "topBarBackgroundColor",
                                                                 "topBarTextColor",
                                                                 "topBarIconColor",
                                                                 "sideBarBackgroundColor",
                                                                 "sideBarTextColor",
                                                                 "sideBarTextSubtitleColor",
                                                                 "sideBarIconColor",
                                                                 "drawerBackgroundColor",
                                                                 "drawerTextTitleColor",
                                                                 "drawerTextHeaderColor",
                                                                 "drawerTextColor",
                                                                 "drawerTextSubtitleColor",
                                                                 "drawerIconColor",
                                                                 "appTextTitleColor",
                                                                 "appTextHeaderColor",
                                                                 "appTextColor",
                                                                 "appTextSubtitleColor",
                                                                 "appIconColor");

  /** The text colors among them, which the light version's drawer also shows calculated. */
  private static final Pattern     TEXT_COLOR           = Pattern.compile("Text(Title|Header|Subtitle)?Color$");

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
            ThemeWrite.THEME,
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
   * Each value is stored as the Theme Edition's drawer stores it: none and
   * initial are not; for an option the version does not store, neither a
   * value equal to the one the drawer starts from (for a color it shows
   * calculated, the calculated value with the rest of the call applied;
   * otherwise the configured or default value, and in the dark version the
   * configured dark value, else the light one) nor a neutral unset or
   * no-repeat over a value nobody set; nor
   * the built-in page background while the default page background is unset
   * or the same; and a light or shared value equal to its default follows
   * that default. A value left out takes again what the theme resolves
   * without it (Automatic, Auto, the light value, a configured value or a
   * default). The calculated values compared are those of the call's result,
   * the values the others depend on decided first, where the drawer keeps the
   * ones it opened with; none, initial, unset and no-repeat are recognised
   * whatever their case and surrounding spaces, once the value passes the
   * checks of acceptedChanges, where the drawer matches them exactly. With both, the app
   * background, border, title and header background colours and a gradient
   * background image set the light version, and the dark one resolves as if only the light one
   * were set, unless it stores the option or the theme's own configuration
   * sets a dark value for it, where it takes the value sent. Three states the
   * drawer cannot set are refused before anything is written: a border size
   * or shadow left without a border color, whether the call sets them or
   * removes the color, which the dark version reads when it has none; a
   * background size, position, repeat or attachment other than unset or
   * no-repeat without a background image file, which the dark version reads
   * from the light one when it has none; and the
   * sticky top bar turned off where the configuration turns it on. Any other
   * value the drawer saves only with another one is stored alone.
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
   *                                    option is both set and reset, when a
   *                                    border size or shadow would be stored
   *                                    without its color or a background size,
   *                                    position, repeat or attachment other
   *                                    than unset or no-repeat without its
   *                                    image file, or when a configured
   *                                    sticky top bar is turned off,
   *                                    when the name is too long or already
   *                                    used, or when nothing is asked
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
      resets.forEach(option -> remove(option, effectiveVersion, shared, light, dark));
      changes.forEach((option, value) -> {
        if (ThemeVariables.isShared(option)) {
          shared.put(option, value);
        } else {
          if (effectiveVersion.isLight()) {
            light.put(option, value);
          }
          if (effectiveVersion.isDark()) {
            dark.put(option, value);
          }
        }
      });
      // each value is then kept only when the Theme Edition's drawer would
      // store it, decided as the values depend on each other: the shared ones,
      // then the light version, then the dark one, each with its text and icon
      // colors last, so that every calculated value compared is the call's result
      ThemeDrawerInputs inputs = new ThemeDrawerInputs(id,
                                             stored,
                                             new ThemeSettings(shared, light, dark),
                                             configuredOf(storedTheme),
                                             new HashMap<>(brandingService.getDefaultThemeStyle()),
                                             username);
      ThemeVersion sharedVersion = effectiveVersion.isLight() ? ThemeVersion.LIGHT : ThemeVersion.DARK;
      List<String> ordered = changes.keySet()
                                    .stream()
                                    .sorted(Comparator.comparing(ThemeValueResolver::isTextKey))
                                    .toList();
      for (String option : ordered) {
        if (ThemeVariables.isShared(option)) {
          keepAsTheDrawer(inputs, sharedVersion, true, option, changes.get(option));
        }
      }
      for (ThemeVersion decided : List.of(ThemeVersion.LIGHT, ThemeVersion.DARK)) {
        if (decided.isLight() ? effectiveVersion.isLight() : effectiveVersion.isDark()) {
          for (String option : ordered) {
            if (!ThemeVariables.isShared(option)) {
              keepAsTheDrawer(inputs, decided, false, option, changes.get(option));
            }
          }
        }
      }
      checkTheDrawerCanSave(inputs, effectiveVersion, changes, resets);
      ThemePublication theme = new ThemePublication(id, null, newName, shared, light, dark, null);
      return new BrandingPublication(stateVersion,
                                     null,
                                     List.of(theme),
                                     new ArrayList<>(),
                                     setInUse ? new ThemeReference(id, null) : null,
                                     null);
    }, ThemeWrite.THEME, username);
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
            uploads.isEmpty() ? ThemeWrite.BRANDING : ThemeWrite.BRANDING_UPLOADS,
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
   * The theme's configured values, as the Theme Edition's drawer reads them:
   * empty maps when none is configured, and no configuration name.
   */
  private ThemeSettings configuredOf(Theme theme) {
    ThemeSettings configured = themeService.getConfiguredSettings(theme);
    Map<String, String> configuredShared = copyOf(configured == null ? null : configured.getShared());
    configuredShared.remove(ThemeService.CONFIG_NAME_KEY);
    return new ThemeSettings(configuredShared,
                             copyOf(configured == null ? null : configured.getLight()),
                             copyOf(configured == null ? null : configured.getDark()));
  }

  private static Map<String, String> copyOf(Map<String, String> values) {
    return values == null ? new HashMap<>() : new HashMap<>(values);
  }

  /**
   * Keeps a value the call put only when the Theme Edition's drawer would
   * store it (social's ThemeSettingsMapper.js fromEditorResult): not none
   * nor initial; not, when the map does not store the option, a value equal
   * to the one the drawer starts from in a version, nor a neutral unset or
   * no-repeat over a value nobody set; not the built-in page background while
   * the default page background is unset or the same; and, in the shared map
   * or the light version, not a value equal to its default.
   */
  private void keepAsTheDrawer(ThemeDrawerInputs inputs,
                               ThemeVersion version,
                               boolean sharedMap,
                               String option,
                               String value) throws IllegalAccessException, ObjectNotFoundException {
    Map<String, String> values = sharedMap ? inputs.edited().getShared() : mapOf(inputs.edited(), version);
    Map<String, String> storedValues = sharedMap ? inputs.stored().getShared() : mapOf(inputs.stored(), version);
    String normalized = value.trim().toLowerCase(Locale.ROOT);
    String defaultValue = defaultOf(inputs, version, option);
    boolean leftOut = NEVER_STORED.contains(normalized)
                      || isBuiltInPageBackground(option, value, defaultValue)
                      || (sharedMap || !version.isDark()) && sameValue(value, defaultValue);
    if (!leftOut && !storedValues.containsKey(option)) {
      String baseline = baseline(inputs, values, version, sharedMap, option);
      leftOut = !sharedMap && sameValue(value, baseline) || isUnset(baseline) && NEUTRAL_VALUES.contains(normalized);
    }
    if (leftOut) {
      values.remove(option);
    }
  }

  /**
   * Refuses, before anything is written, three states the Theme Edition
   * cannot set (social's ThemeStylingMixin.js and BackgroundInput.vue), whose
   * next Apply drops the border size and shadow, the size, position and
   * repeat of the application, title and header backgrounds, and the sticky
   * top bar turned off: a border size or shadow
   * left without a border color, whether the call sets them in a version it
   * writes or removes the color, which the dark version reads when it has none
   * of its own; a background size, position, repeat or attachment other than a
   * neutral value without a background image file in its version, the dark
   * version reading the light one's when it has none (a gradient is not one);
   * and the sticky top bar turned off where the configuration
   * turns it on, which the drawer never sends.
   */
  private static void checkTheDrawerCanSave(ThemeDrawerInputs inputs,
                                            ThemeVersion version,
                                            Map<String, String> changes,
                                            Set<String> resets) {
    ThemeSettings edited = inputs.edited();
    List<ThemeVersion> written = Stream.of(ThemeVersion.LIGHT, ThemeVersion.DARK)
                                       .filter(decided -> decided.isLight() ? version.isLight() : version.isDark())
                                       .toList();
    boolean colorChanged = changes.containsKey(APP_BORDER_COLOR) || resets.contains(APP_BORDER_COLOR);
    // the dark version reads the light color when it has none of its own
    List<ThemeVersion> reached = colorChanged && version.isLight() ? List.of(ThemeVersion.LIGHT, ThemeVersion.DARK) : written;
    for (String option : BORDER_COMPANIONS) {
      if (!colorChanged && !changes.containsKey(option)) {
        continue;
      }
      for (ThemeVersion decided : storing(edited, reached, option)) {
        if (isMissing(valueIn(inputs, decided, APP_BORDER_COLOR))) {
          throw new IllegalArgumentException(String.format(BORDER_WITHOUT_COLOR, option));
        }
      }
    }
    for (Map.Entry<String, String> change : changes.entrySet()) {
      String option = change.getKey();
      String value = change.getValue().trim();
      List<ThemeVersion> storing = storing(edited, written, option);
      if (ThemeVariables.TOP_BAR_STICKY.equals(option)
          && !storing.isEmpty()
          && "false".equalsIgnoreCase(value)
          && Boolean.parseBoolean(StringUtils.trim(defaultOf(inputs, ThemeVersion.LIGHT, option)))) {
        throw new IllegalArgumentException(STICKY_TOP_BAR_CONFIGURED);
      }
      String imageFile = backgroundImageFileOf(option);
      if (imageFile != null && !NEUTRAL_VALUES.contains(value.toLowerCase(Locale.ROOT))) {
        for (ThemeVersion decided : storing) {
          if (isMissing(valueIn(inputs, decided, imageFile))) {
            throw new IllegalArgumentException(String.format(BACKGROUND_WITHOUT_IMAGE, option));
          }
        }
      }
    }
  }

  /**
   * @return the versions the call writes whose edited settings store the
   *         option, in their own map or, for a shared option, in the shared one
   */
  private static List<ThemeVersion> storing(ThemeSettings edited, List<ThemeVersion> written, String option) {
    boolean shared = ThemeVariables.isShared(option);
    return written.stream()
                  .filter(decided -> (shared ? edited.getShared() : mapOf(edited, decided)).containsKey(option))
                  .toList();
  }

  /**
   * @return the background image file key an image option goes with, null
   *         for an option that goes with none
   */
  private static String backgroundImageFileOf(String option) {
    return Stream.of("BackgroundSize", "BackgroundPosition", "BackgroundRepeat", "BackgroundAttachment")
                 .filter(option::endsWith)
                 .findFirst()
                 .map(suffix -> option.substring(0, option.length() - suffix.length()) + ThemeOptions.BACKGROUND_IMAGE_SUFFIX
                     + ThemeVariables.FILE_SUFFIX)
                 .orElse(null);
  }

  /**
   * The value a version resolves for an option once the call is applied, as
   * the drawer merges it: for the dark version its stored then configured
   * value, then for both versions the light stored then configured value,
   * the shared stored then configured value, else the platform default. The
   * first of these that holds the option decides, a blank value included.
   *
   * @return the value, null when it is missing
   */
  private static String valueIn(ThemeDrawerInputs inputs, ThemeVersion version, String option) {
    ThemeSettings edited = inputs.edited();
    ThemeSettings configured = inputs.configured();
    Stream<Map<String, String>> layers = Stream.of(edited.getLight(),
                                                   configured.getLight(),
                                                   edited.getShared(),
                                                   configured.getShared(),
                                                   inputs.defaults());
    if (version.isDark()) {
      layers = Stream.concat(Stream.of(edited.getDark(), configured.getDark()), layers);
    }
    String value = layers.filter(layer -> layer != null && layer.containsKey(option))
                         .map(layer -> layer.get(option))
                         .findFirst()
                         .orElse(null);
    return isMissing(value) ? null : value;
  }

  private static boolean isMissing(String value) {
    return StringUtils.isBlank(value) || NEVER_STORED.contains(value.trim().toLowerCase(Locale.ROOT))
           || "unset".equalsIgnoreCase(value.trim());
  }

  /**
   * The value the drawer of a version starts from for an option the map does
   * not store: the value the theme service calculates, the rest of the call
   * applied, for a color the drawer shows calculated (in the dark version, and
   * the text colors of the light one) when nothing is configured for it;
   * otherwise the platform default, under the shared, the light and, for the
   * dark version, the dark values, the last one set winning, as the drawer
   * merges them.
   */
  private String baseline(ThemeDrawerInputs inputs,
                          Map<String, String> values,
                          ThemeVersion version,
                          boolean sharedMap,
                          String option) throws IllegalAccessException, ObjectNotFoundException {
    boolean dark = version.isDark();
    ThemeSettings configured = inputs.configured();
    if (DISPLAYED_COLORS.contains(option) && !mapOf(configured, version).containsKey(option)
        && (dark || TEXT_COLOR.matcher(option).find())) {
      String resolved = resolvedWithout(inputs, values, option, dark);
      if (StringUtils.isNotEmpty(resolved)) {
        return resolved;
      }
    }
    List<Map<String, String>> layers = new ArrayList<>();
    layers.add(inputs.defaults());
    layers.add(configured.getShared());
    if (!sharedMap) {
      layers.add(inputs.edited().getShared());
    }
    layers.add(configured.getLight());
    if (dark) {
      layers.add(inputs.edited().getLight());
      layers.add(configured.getDark());
    }
    String baseline = null;
    for (Map<String, String> layer : layers) {
      if (layer.containsKey(option)) {
        baseline = layer.get(option);
      }
    }
    return baseline;
  }

  /**
   * The value the theme service resolves for an option of a version with the
   * rest of the call applied and that option left out of the map.
   */
  private String resolvedWithout(ThemeDrawerInputs inputs,
                                 Map<String, String> values,
                                 String option,
                                 boolean dark) throws IllegalAccessException, ObjectNotFoundException {
    String value = values.remove(option);
    try {
      ThemeSettings stored = inputs.stored();
      ThemeSettings edited = inputs.edited();
      ThemePublication preview = new ThemePublication(inputs.id(),
                                                      null,
                                                      null,
                                                      previewOf(edited.getShared(), stored.getShared()),
                                                      previewOf(edited.getLight(), stored.getLight()),
                                                      previewOf(edited.getDark(), stored.getDark()),
                                                      null);
      ResolvedTheme resolved = themeService.resolve(preview, inputs.username());
      return (dark ? resolved.getDark() : resolved.getLight()).get(option);
    } finally {
      values.put(option, value);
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
   * The default the drawer compares a value with: the configured shared
   * value, else the configured one of the version, else the platform's,
   * the first one set, even blank.
   */
  private static String defaultOf(ThemeDrawerInputs inputs, ThemeVersion version, String option) {
    ThemeSettings configured = inputs.configured();
    return ObjectUtils.firstNonNull(configured.getShared().get(option),
                                    mapOf(configured, version).get(option),
                                    inputs.defaults().get(option));
  }

  /**
   * The built-in page background, which the drawer never stores while the
   * default page background is unset or the same.
   */
  private static boolean isBuiltInPageBackground(String option, String value, String defaultValue) {
    return ThemeOptions.PAGE_BACKGROUND_COLOR.equals(option)
           && ThemeColorCalculator.sameColor(value, ThemeColorCalculator.LIGHT_PAGE_BACKGROUND)
           && (defaultValue == null || ThemeColorCalculator.sameColor(defaultValue, ThemeColorCalculator.LIGHT_PAGE_BACKGROUND));
  }

  private static boolean isUnset(String value) {
    return value == null || value.isEmpty() || "initial".equals(value);
  }

  private static Map<String, String> mapOf(ThemeSettings settings, ThemeVersion version) {
    return version.isDark() ? settings.getDark() : settings.getLight();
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
   * Publishes what the builder makes from the state it reads; a publication
   * that meets a state changed since that read is built and published once
   * more, unless it carries uploads, which the theme service removes on a
   * conflict.
   */
  private void publish(Callable<BrandingPublication> builder, ThemeWrite write, String username) throws IllegalAccessException,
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
          throw new IllegalStateException(write.getNotSaved());
        } else if (!write.isRetried() || attempt > 1) {
          LOG.debug("Branding or themes changed meanwhile for {}", username, e);
          throw new IllegalStateException(write.getChanged());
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

  private static BrandingPublication build(Callable<BrandingPublication> builder, ThemeWrite write) throws ObjectNotFoundException {
    try {
      return builder.call();
    } catch (ObjectNotFoundException | RuntimeException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException(write.getNotSaved(), e);
    }
  }

  private static RuntimeException refusal(IllegalArgumentException e, ThemeWrite write, String username) throws IllegalAccessException {
    String code = StringUtils.defaultString(e.getMessage());
    LOG.debug("Theme change refused to {}", username, e);
    if (ThemeService.DEFAULT_THEME_RENAME_MESSAGE.equals(code)) {
      throw new IllegalAccessException(DEFAULT_THEME_RENAME);
    }
    if (code.startsWith(OPTIONS_NOT_ACCEPTED + ": ")) {
      // a refusal of this service's own, already worded for the agent
      return new IllegalArgumentException(code);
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
    return new IllegalStateException(write.getNotSaved());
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
