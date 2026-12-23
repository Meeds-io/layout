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

import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.resources.LocaleConfigService;

import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.plugin.ApplicationSettingsPlugin;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.social.cms.service.WindowKindService;
import io.meeds.social.hidden.service.HiddenApplicationService;
import io.meeds.social.hidden.service.HiddenApplicationService.WindowWrite;
import io.meeds.social.util.JsonUtils;
import io.meeds.social.util.SettingsTranslationUtils;

import jakarta.annotation.PostConstruct;

/**
 * Configures a window that keeps its whole settings as JSON in its
 * {@code settings} preference: a draft window has its own, so the live one
 * never changes before the publication. Allow hiding is the exception: kept
 * by the window's name, which a draft shares with its live window, it applies
 * to users at once, as the window's drawer applies it.
 *
 * @param <T> the settings, compared by value
 */
public abstract class JsonPreferenceSettingsPlugin<T> implements ApplicationSettingsPlugin {

  public static final String           SETTINGS_PREFERENCE = "settings";

  public static final String           ALLOW_HIDING        = "allow_hiding";

  /** The window's preference holding its setting name */
  public static final String           NAME_PREFERENCE     = "name";

  public static final String           SITE_WITHOUT_PAGE   = "not configurable before the site has a page: application";

  private static final Log             LOG                 = ExoLogger.getLogger(JsonPreferenceSettingsPlugin.class);

  @Autowired
  protected LocaleConfigService        localeConfigService;

  @Autowired
  private WindowKindService            windowKindService;

  @Autowired
  private ApplicationSettingsService   applicationSettingsService;

  @Autowired
  private HiddenApplicationService     hiddenApplicationService;

  /**
   * @param  json the stored settings, null for the default ones
   * @return      complete settings
   */
  protected abstract T parse(String json);

  /**
   * @param username user reading the settings, who is told only what they can see
   */
  protected abstract Map<String, Object> toOptions(T settings, String username);

  /**
   * @return new settings, the stored ones with the given options changed
   */
  protected abstract T merge(T stored, Map<String, Object> options, String username) throws ObjectNotFoundException;

  /**
   * @return the type the window keeps Allow hiding under, its CMS content type
   */
  protected abstract String getHiddenApplicationType();

  protected abstract boolean isHidingAllowed(T settings);

  protected abstract void setHidingAllowed(T settings, boolean allowed);

  @PostConstruct
  public void init() {
    applicationSettingsService.addPlugin(this);
  }

  @Override
  public boolean isConfigurableInSiteContainer() {
    return true;
  }

  @Override
  public Map<String, Object> read(ApplicationSettingsContext context) {
    return toOptions(getStored(context), context.getUsername());
  }

  @Override
  public void validate(ApplicationSettingsContext context, Map<String, Object> settings) throws IllegalAccessException,
                                                                                         ObjectNotFoundException {
    checkEditor(context);
    T stored = getStored(context);
    checkHidingChange(context, stored, merge(stored, settings, context.getUsername()));
  }

  @Override
  public void apply(ApplicationSettingsContext context, Map<String, Object> settings) throws IllegalAccessException,
                                                                                      ObjectNotFoundException {
    checkEditor(context);
    T stored = getStored(context);
    T changed = merge(stored, settings, context.getUsername());
    if (changed.equals(stored)) {
      return;
    }
    checkHidingChange(context, stored, changed);
    String name = getEditableName(context);
    boolean hidingChanged = isHidingAllowed(changed) != isHidingAllowed(stored);
    // The settings carry Allow hiding to a copy of the window, which takes it at its first display
    Map<String, String> preferences = Map.of(SETTINGS_PREFERENCE, JsonUtils.toJsonString(changed));
    if (hidingChanged && name != null) {
      // Turned off, every user's choice is cleared, so the window is back for everyone
      setHidingAllowed(name, isHidingAllowed(changed), () -> applicationSettingsService.updatePreferences(context, preferences));
    } else {
      applicationSettingsService.updatePreferences(context, preferences);
    }
  }

  /**
   * Refuses an Allow hiding change on a named window the user cannot edit, at
   * the validation too, so that no window of a call is written before it
   */
  private void checkHidingChange(ApplicationSettingsContext context, T stored, T changed) throws IllegalAccessException {
    if (isHidingAllowed(changed) != isHidingAllowed(stored) && getEditableName(context) == null
        && StringUtils.isNotBlank(context.getPreferences().get(NAME_PREFERENCE))) {
      // The block applies the hiding service's option only: its JSON key alone would report a change it does not make
      throw new IllegalAccessException(ApplicationSettingsService.APPLICATION_NOT_ALLOWED);
    }
  }

  /**
   * Writes the option and the window in one transaction, as the drawers do: a
   * failed window write rolls back the option and the choices a turn off cleared
   */
  private void setHidingAllowed(String name, boolean allowed, WindowWrite<Exception> windowWrite) throws IllegalAccessException,
                                                                                                  ObjectNotFoundException {
    try {
      hiddenApplicationService.setHideAllowed(getHiddenApplicationType(), name, allowed, windowWrite);
    } catch (IllegalAccessException | ObjectNotFoundException | RuntimeException e) {
      throw e;
    } catch (Exception e) {
      // The window write throws nothing else
      throw new IllegalStateException(e);
    }
  }

  protected Set<String> getPlatformLanguages() {
    return SettingsTranslationUtils.getPlatformLanguages(localeConfigService);
  }

  protected String getDefaultLanguage() {
    return SettingsTranslationUtils.getDefaultLanguage(localeConfigService);
  }

  /**
   * As the portlet does, unreadable settings are the default ones, and Allow
   * hiding is the one kept by the window's name for a reader who can view
   * that window, as Hidden content decides it: the settings only carry it to a
   * copy, and any other reader gets the settings' key
   */
  private T getStored(ApplicationSettingsContext context) {
    T stored;
    try {
      stored = parse(context.getPreferences().get(SETTINGS_PREFERENCE));
    } catch (IllegalArgumentException e) {
      LOG.warn("Unreadable settings of application {}, the default ones are used", context.getApplicationId(), e);
      stored = parse(null);
    }
    String name = context.getPreferences().get(NAME_PREFERENCE);
    if (StringUtils.isNotBlank(name)
        && hiddenApplicationService.canView(getHiddenApplicationType(), name, context.getUsername())) {
      setHidingAllowed(stored, hiddenApplicationService.isHideAllowed(getHiddenApplicationType(), name));
    }
    return stored;
  }

  /**
   * @return the window's name when the user can edit the window it names, as
   *         its drawer requires: a page editor can write any name in a preference
   */
  private String getEditableName(ApplicationSettingsContext context) {
    String name = context.getPreferences().get(NAME_PREFERENCE);
    return StringUtils.isNotBlank(name)
        && windowKindService.canEditSettings(getHiddenApplicationType(), name, context.getUsername()) ? name : null;
  }

  private void checkEditor(ApplicationSettingsContext context) throws IllegalAccessException {
    String pageReference = context.getPageReference();
    if (context.isSiteContainer() && StringUtils.isBlank(pageReference)) {
      throw new IllegalArgumentException(SITE_WITHOUT_PAGE);
    }
    String username = context.getUsername();
    // One right per kind of window: the site's in a site container, the page-content one on a page
    boolean allowed = context.isSiteContainer() ? windowKindService.canEditSiteLayoutWindowSettings(context.getSiteKey(), username) :
                                                 windowKindService.canEditPageWindowSettings(pageReference, username);
    if (!allowed) {
      throw new IllegalAccessException(ApplicationSettingsService.APPLICATION_NOT_ALLOWED);
    }
  }

}
