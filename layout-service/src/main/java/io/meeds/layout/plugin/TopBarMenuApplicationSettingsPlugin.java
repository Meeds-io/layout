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
package io.meeds.layout.plugin;

import static io.meeds.layout.constant.TopBarMenuPreferences.BOOLEAN_PREFERENCES;
import static io.meeds.layout.constant.TopBarMenuPreferences.ENUMERATED_VALUES;
import static io.meeds.layout.constant.TopBarMenuPreferences.NAMES;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import org.exoplatform.commons.exception.ObjectNotFoundException;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.util.TopBarMenuPreferencesValidator;

import jakarta.annotation.PostConstruct;

/**
 * Makes the display options of the top bar navigation application
 * configurable by the layout tools, with the checks of its drawer: the
 * options are preferences of its window, in a site layout.
 */
@Component
public class TopBarMenuApplicationSettingsPlugin implements ApplicationSettingsPlugin {

  private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
      Map.entry(TopBarMenuPreferences.SELECTED_ITEM_STYLE, "How the entry of the current page is marked: a line under it, a background, or its text color"),
      Map.entry(TopBarMenuPreferences.SELECTED_ITEM_COLOR, "The color of that mark and of a hovered submenu entry, a CSS hex color of 3, 4, 6 or 8 digits; an empty text restores the site's primary color"),
      Map.entry(TopBarMenuPreferences.SUBMENUS, "How submenus are shown: a list, or columns, one per group of the submenu"),
      Map.entry(TopBarMenuPreferences.SUBMENU_COLUMNS, "The groups shown on 2 columns when submenus are shown in columns, a JSON text: {\"<name of the page in the top bar>\": {\"<name of the group in its submenu>\": 2}}, by the names the pages have in the site navigation, not their labels; a group it does not name has 1 column, and an empty text restores 1 column everywhere"),
      Map.entry(TopBarMenuPreferences.SUBMENU_CARDS, "The card shown at the end of a submenu when submenus are shown in columns, a JSON text: {\"<name of the page in the top bar>\": {\"show\": true, \"label\": {\"en\": \"...\"}, \"title\": {\"en\": \"...\"}, \"text\": {\"en\": \"...\"}, \"linkLabel\": {\"en\": \"...\"}, \"url\": \"...\", \"sameTab\": true, \"color\": \"#...\"}}; every field is optional and each text is given by language; the url is an http, https, mailto or tel address, a path of the site or an anchor; the color is a CSS hex color of 3, 4, 6 or 8 digits; the value replaces every card, and an empty text removes them all. The card's image is set and removed in the site layout editor only: it stays stored when its card is removed, and shows again with a new card of the same page"),
      Map.entry(TopBarMenuPreferences.OPEN_SUBMENUS_ON, "Whether a submenu opens when the pointer is over its entry or on a click"),
      Map.entry(TopBarMenuPreferences.SHOW_ICONS_IN_TOP_BAR, "Whether the page icons show before the entries of the top bar"),
      Map.entry(TopBarMenuPreferences.SHOW_ICONS_IN_SUBMENUS, "Whether the page icons show before the entries of the submenus"),
      Map.entry(TopBarMenuPreferences.SHOW_DESCRIPTIONS_IN_SUBMENUS, "Whether the page descriptions show under the entries of the submenus, for the pages that have one"),
      Map.entry(TopBarMenuPreferences.ON_SCROLL, "What the top bar does when the page scrolls; an empty text restores the choice in force before the option: sticky when the site branding or the top banner section's own option makes it so"),
      Map.entry(TopBarMenuPreferences.AT_TOP, "The top bar's background at the top of the page: solid, or transparent over the first section"),
      Map.entry(TopBarMenuPreferences.MOBILE, "How the menu shows on a mobile: a menu button opening a full-screen menu, or scrolling tabs"));

  @Autowired(required = false)
  private ApplicationSettingsService       applicationSettingsService;

  @Autowired
  private LayoutAclService                 aclService;

  @PostConstruct
  public void init() {
    if (applicationSettingsService != null) {
      applicationSettingsService.addPlugin(this);
    }
  }

  @Override
  public String getPortletName() {
    return TopBarMenuPreferences.PORTLET_NAME;
  }

  @Override
  public boolean isConfigurableInSiteContainer() {
    return true;
  }

  @Override
  public Map<String, Object> getSettingsSchema() {
    Map<String, Object> properties = new LinkedHashMap<>();
    for (String name : NAMES) {
      Map<String, Object> property = new LinkedHashMap<>();
      if (ENUMERATED_VALUES.containsKey(name)) {
        property.put("type", "string");
        List<String> values = ENUMERATED_VALUES.get(name);
        property.put("enum", values);
      } else if (BOOLEAN_PREFERENCES.contains(name)) {
        property.put("type", "boolean");
      } else {
        property.put("type", "string");
      }
      property.put("description", DESCRIPTIONS.get(name));
      properties.put(name, property);
    }
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", properties);
    return schema;
  }

  @Override
  public Map<String, Object> read(ApplicationSettingsContext context) {
    Map<String, Object> settings = new LinkedHashMap<>();
    for (String name : NAMES) {
      String value = context.getPreferences() == null ? null : context.getPreferences().get(name);
      if (value != null) {
        settings.put(name, BOOLEAN_PREFERENCES.contains(name) ? Boolean.valueOf(value) : value);
      }
    }
    return settings.isEmpty() ? null : settings; // NOSONAR
  }

  @Override
  public void validate(ApplicationSettingsContext context, Map<String, Object> settings) throws IllegalAccessException {
    checkCanEdit(context);
    toPreferences(settings);
  }

  @Override
  public void apply(ApplicationSettingsContext context, Map<String, Object> settings) throws IllegalAccessException,
                                                                                       ObjectNotFoundException {
    checkCanEdit(context);
    applicationSettingsService.updatePreferences(context, toPreferences(settings));
  }

  private void checkCanEdit(ApplicationSettingsContext context) throws IllegalAccessException {
    if (context.getSiteKey() == null || !aclService.canEditSite(context.getSiteKey(), context.getUsername())) {
      throw new IllegalAccessException(ApplicationSettingsService.APPLICATION_NOT_ALLOWED);
    }
  }

  /**
   * @return the settings as preferences: a boolean as its text, an empty
   *         text as a removal of the stored value
   * @throws IllegalArgumentException with the tools' fixed refusal naming the
   *                                    first option refused
   */
  private Map<String, String> toPreferences(Map<String, Object> settings) {
    Map<String, String> preferences = new LinkedHashMap<>();
    for (Map.Entry<String, Object> setting : settings.entrySet()) {
      String name = setting.getKey();
      Object value = setting.getValue();
      if (BOOLEAN_PREFERENCES.contains(name) && !(value instanceof Boolean)) {
        throw notAccepted(name);
      } else if (!BOOLEAN_PREFERENCES.contains(name) && !(value instanceof String)) {
        throw notAccepted(name);
      }
      String text = String.valueOf(value);
      preferences.put(name, text.isEmpty() ? null : text);
    }
    String refused = TopBarMenuPreferencesValidator.findRefused(preferences);
    if (refused != null) {
      throw notAccepted(refused);
    }
    return preferences;
  }

  private IllegalArgumentException notAccepted(String option) {
    return new IllegalArgumentException(String.format(ApplicationSettingsService.VALUE_NOT_ACCEPTED, option));
  }

}
