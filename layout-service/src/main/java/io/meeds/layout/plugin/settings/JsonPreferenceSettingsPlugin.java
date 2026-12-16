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

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.services.security.Identity;

import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.plugin.ApplicationSettingsPlugin;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.social.cms.service.CMSService;
import io.meeds.social.util.JsonUtils;

import jakarta.annotation.PostConstruct;

/**
 * Configures a window that keeps its whole settings as JSON in its
 * {@code settings} preference: a draft window has its own, so the live one
 * never changes before the publication
 *
 * @param <T> the settings, compared by value
 */
public abstract class JsonPreferenceSettingsPlugin<T> implements ApplicationSettingsPlugin {

  public static final String           SETTINGS_PREFERENCE = "settings";

  public static final String           NAME_PREFERENCE     = "name";

  public static final String           ALLOW_HIDING        = "allow_hiding";

  public static final String           SITE_WITHOUT_PAGE   = "not configurable before the site has a page: application";

  private static final Log             LOG                 = ExoLogger.getLogger(JsonPreferenceSettingsPlugin.class);

  @Autowired
  protected LocaleConfigService        localeConfigService;

  @Autowired
  private CMSService                   cmsService;

  @Autowired
  private UserACL                      userAcl;

  @Autowired
  private ApplicationSettingsService   applicationSettingsService;

  /**
   * @param  json the stored settings, null for the default ones
   * @return      complete settings
   */
  protected abstract T parse(String json);

  protected abstract Map<String, Object> toOptions(T settings);

  /**
   * @return new settings, the stored ones with the given options changed
   */
  protected abstract T merge(T stored, Map<String, Object> options, String username) throws ObjectNotFoundException;

  /**
   * @return whether the settings let each user hide the window for themselves
   */
  protected abstract boolean isHidingAllowed(T settings);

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
    return toOptions(getStored(context));
  }

  @Override
  public void validate(ApplicationSettingsContext context, Map<String, Object> settings) throws IllegalAccessException,
                                                                                         ObjectNotFoundException {
    checkEditor(context);
    merge(getStored(context), settings, context.getUsername());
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
    Map<String, String> preferences = new LinkedHashMap<>();
    if (isHidingAllowed(stored) != isHidingAllowed(changed)) {
      // Hiding is recorded by setting name, which a draft shares with the live window: without it, it gets its own record
      preferences.put(NAME_PREFERENCE, null);
    }
    preferences.put(SETTINGS_PREFERENCE, JsonUtils.toJsonString(changed));
    applicationSettingsService.updatePreferences(context, preferences);
  }

  /**
   * @return the languages a text can be given in: the platform's, and those
   *         already stored, so that a value read is accepted when sent back
   */
  protected Set<String> getLanguages(Map<String, String> stored) {
    Set<String> languages = new HashSet<>();
    localeConfigService.getLocalConfigs().forEach(config -> languages.add(config.getLocale().toLanguageTag()));
    if (stored != null) {
      languages.addAll(stored.keySet());
    }
    return languages;
  }

  protected String getDefaultLanguage() {
    return localeConfigService.getDefaultLocaleConfig().getLocale().toLanguageTag();
  }

  /** As the portlet does, unreadable settings are the default ones */
  private T getStored(ApplicationSettingsContext context) {
    try {
      return parse(context.getPreferences().get(SETTINGS_PREFERENCE));
    } catch (IllegalArgumentException e) {
      LOG.warn("Unreadable settings of application {}, the default ones are used", context.getApplicationId(), e);
      return parse(null);
    }
  }

  private void checkEditor(ApplicationSettingsContext context) throws IllegalAccessException {
    String pageReference = context.getPageReference();
    if (context.isSiteContainer() && StringUtils.isBlank(pageReference)) {
      throw new IllegalArgumentException(SITE_WITHOUT_PAGE);
    }
    Identity identity = StringUtils.isBlank(context.getUsername()) ? null : userAcl.getUserIdentity(context.getUsername());
    if (identity == null || StringUtils.isBlank(pageReference)
        || !cmsService.hasEditPermission(identity, pageReference, context.getSpaceId())) {
      throw new IllegalAccessException(ApplicationSettingsService.APPLICATION_NOT_ALLOWED);
    }
  }

}
