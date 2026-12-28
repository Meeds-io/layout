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
package io.meeds.layout.util;

import static io.meeds.layout.constant.TopBarMenuPreferences.BOOLEAN_PREFERENCES;
import static io.meeds.layout.constant.TopBarMenuPreferences.COLOR_PATTERN;
import static io.meeds.layout.constant.TopBarMenuPreferences.COLOR_PREFERENCES;
import static io.meeds.layout.constant.TopBarMenuPreferences.ENUMERATED_VALUES;
import static io.meeds.layout.constant.TopBarMenuPreferences.NAMES;
import static io.meeds.layout.constant.TopBarMenuPreferences.SUBMENU_COLUMNS;

import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks the display options of the top bar navigation application before
 * any write, whatever path they come by: the site layout editor's drawer or
 * the layout tools.
 */
public final class TopBarMenuPreferencesValidator {

  public static final String UNKNOWN_PREFERENCE = "layout.topBarMenu.unknownPreference";

  public static final String INVALID_VALUE      = "layout.topBarMenu.invalidValue";

  /** The longest JSON text accepted for a structured preference */
  public static final int    MAX_JSON_LENGTH    = 10000;

  private static final int   MAX_COLUMNS        = 2;

  /** Refuses what follows the JSON value, and a name given twice */
  private static final ObjectReader STRICT_JSON = JsonMapper.shared().readerFor(JsonNode.class)
                                                                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                                                                          DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);

  private TopBarMenuPreferencesValidator() {
    // Utility class
  }

  /**
   * @param  preferences              the preferences to write; a null value
   *                                    removes the stored one, so the menu
   *                                    displays that option as it does
   *                                    when none was ever set
   * @throws IllegalArgumentException with {@link #UNKNOWN_PREFERENCE} for a
   *                                    name that is not a display option,
   *                                    {@link #INVALID_VALUE} for a value
   *                                    the option does not accept
   */
  public static void validate(Map<String, String> preferences) {
    if (preferences == null) {
      throw new IllegalArgumentException(INVALID_VALUE);
    }
    preferences.forEach(TopBarMenuPreferencesValidator::validate);
  }

  /**
   * @return the name of the first preference the given ones refuse, null
   *         when every one is accepted
   */
  public static String findRefused(Map<String, String> preferences) {
    for (Map.Entry<String, String> preference : preferences.entrySet()) {
      try {
        validate(preference.getKey(), preference.getValue());
      } catch (IllegalArgumentException e) {
        return preference.getKey();
      }
    }
    return null;
  }

  private static void validate(String name, String value) {
    if (name == null || !NAMES.contains(name)) {
      throw new IllegalArgumentException(UNKNOWN_PREFERENCE);
    } else if (value == null) {
      return;
    }
    boolean accepted;
    if (ENUMERATED_VALUES.containsKey(name)) {
      accepted = ENUMERATED_VALUES.get(name).contains(value);
    } else if (BOOLEAN_PREFERENCES.contains(name)) {
      accepted = "true".equals(value) || "false".equals(value);
    } else if (COLOR_PREFERENCES.contains(name)) {
      accepted = COLOR_PATTERN.matcher(value).matches();
    } else if (SUBMENU_COLUMNS.equals(name)) {
      accepted = isSubmenuColumns(value);
    } else {
      accepted = false;
    }
    if (!accepted) {
      throw new IllegalArgumentException(INVALID_VALUE);
    }
  }

  private static boolean isSubmenuColumns(String value) {
    if (value.length() > MAX_JSON_LENGTH) {
      return false;
    }
    try {
      JsonNode pages = STRICT_JSON.readTree(value);
      return pages != null && pages.isObject() && all(pages, groups -> groups.isObject()
                                                                       && all(groups, TopBarMenuPreferencesValidator::isColumnsCount));
    } catch (JacksonException e) {
      return false;
    }
  }

  private static boolean isColumnsCount(JsonNode columns) {
    return columns.isInt() && columns.intValue() >= 1 && columns.intValue() <= MAX_COLUMNS;
  }

  private static boolean all(JsonNode object, Predicate<JsonNode> predicate) {
    return StreamSupport.stream(object.spliterator(), false).allMatch(predicate);
  }

}
