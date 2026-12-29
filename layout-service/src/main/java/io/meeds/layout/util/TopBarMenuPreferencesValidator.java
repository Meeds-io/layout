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
import static io.meeds.layout.constant.TopBarMenuPreferences.CARD_COLOR;
import static io.meeds.layout.constant.TopBarMenuPreferences.CARD_FIELDS;
import static io.meeds.layout.constant.TopBarMenuPreferences.CARD_TEXTS;
import static io.meeds.layout.constant.TopBarMenuPreferences.CARD_URL;
import static io.meeds.layout.constant.TopBarMenuPreferences.COLOR_PATTERN;
import static io.meeds.layout.constant.TopBarMenuPreferences.COLOR_PREFERENCES;
import static io.meeds.layout.constant.TopBarMenuPreferences.ENUMERATED_VALUES;
import static io.meeds.layout.constant.TopBarMenuPreferences.NAMES;
import static io.meeds.layout.constant.TopBarMenuPreferences.SUBMENU_CARDS;
import static io.meeds.layout.constant.TopBarMenuPreferences.SUBMENU_COLUMNS;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

  /** The longest JSON text accepted for the cards, whose texts are kept in every language */
  public static final int    MAX_CARDS_LENGTH   = 50000;

  public static final int    MAX_CARD_TEXT      = 1000;

  public static final int    MAX_CARD_URL       = 2000;

  private static final int   MAX_COLUMNS        = 2;

  private static final Pattern     LANGUAGE_PATTERN = Pattern.compile("[a-zA-Z]{2,3}(?:[-_][a-zA-Z0-9]{2,8})?");

  private static final Pattern     SCHEME_PATTERN   = Pattern.compile("([a-zA-Z][a-zA-Z0-9+.-]*):.+");

  private static final Set<String> ALLOWED_SCHEMES  = Set.of("http", "https", "mailto", "tel");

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
    } else if (SUBMENU_CARDS.equals(name)) {
      accepted = isSubmenuCards(value);
    } else {
      accepted = false;
    }
    if (!accepted) {
      throw new IllegalArgumentException(INVALID_VALUE);
    }
  }

  private static boolean isSubmenuColumns(String value) {
    return isPages(value,
                   MAX_JSON_LENGTH,
                   groups -> groups.isObject() && all(groups, TopBarMenuPreferencesValidator::isColumnsCount));
  }

  private static boolean isSubmenuCards(String value) {
    return isPages(value, MAX_CARDS_LENGTH, TopBarMenuPreferencesValidator::isCard);
  }

  /** Whether the text is a JSON object whose values, one per page, are all accepted */
  private static boolean isPages(String value, int maxLength, Predicate<JsonNode> predicate) {
    if (value.length() > maxLength) {
      return false;
    }
    try {
      JsonNode pages = STRICT_JSON.readTree(value);
      return pages != null && pages.isObject() && all(pages, predicate);
    } catch (JacksonException e) {
      return false;
    }
  }

  private static boolean isCard(JsonNode card) {
    return card.isObject() && card.properties().stream().allMatch(field -> isCardField(field.getKey(), field.getValue()));
  }

  private static boolean isCardField(String name, JsonNode value) {
    if (!CARD_FIELDS.contains(name)) {
      return false;
    } else if (CARD_TEXTS.contains(name)) {
      return value.isObject()
             && value.properties()
                     .stream()
                     .allMatch(text -> LANGUAGE_PATTERN.matcher(text.getKey()).matches() && text.getValue().isString()
                                       && text.getValue().stringValue().length() <= MAX_CARD_TEXT);
    } else if (CARD_URL.equals(name)) {
      return value.isString() && isAllowedUrl(value.stringValue());
    } else if (CARD_COLOR.equals(name)) {
      return value.isString() && COLOR_PATTERN.matcher(value.stringValue()).matches();
    } else {
      return value.isBoolean();
    }
  }

  /**
   * Whether an address is an http, https, mailto or tel one, a path of the
   * site starting with one slash, or an anchor. A whitespace, control or
   * invisible character is refused wherever it is: browsers drop some of
   * them, so the scheme they open is not the one read here.
   */
  private static boolean isAllowedUrl(String url) {
    if (url.isEmpty() || url.length() > MAX_CARD_URL || url.codePoints().anyMatch(TopBarMenuPreferencesValidator::isIgnorable)) {
      return false;
    } else if (url.charAt(0) == '#') {
      return true;
    } else if (url.charAt(0) == '/') {
      return url.length() == 1 || (url.charAt(1) != '/' && url.charAt(1) != '\\');
    }
    Matcher matcher = SCHEME_PATTERN.matcher(url);
    return matcher.matches() && ALLOWED_SCHEMES.contains(matcher.group(1).toLowerCase(Locale.ROOT));
  }

  private static boolean isIgnorable(int character) {
    return Character.isWhitespace(character) || Character.isSpaceChar(character) || Character.isISOControl(character)
           || Character.getType(character) == Character.FORMAT;
  }

  private static boolean isColumnsCount(JsonNode columns) {
    return columns.isInt() && columns.intValue() >= 1 && columns.intValue() <= MAX_COLUMNS;
  }

  private static boolean all(JsonNode object, Predicate<JsonNode> predicate) {
    return StreamSupport.stream(object.spliterator(), false).allMatch(predicate);
  }

}
