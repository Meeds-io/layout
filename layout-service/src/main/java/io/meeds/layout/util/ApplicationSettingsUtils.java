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
package io.meeds.layout.util;

import static io.meeds.layout.service.ApplicationSettingsService.VALUE_NOT_ACCEPTED;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.apache.commons.lang3.StringUtils;

/**
 * Checks the values of an application settings object and writes its JSON
 * schema, every refusal being {@code value is not accepted for <option>}
 */
public class ApplicationSettingsUtils {

  private ApplicationSettingsUtils() {
    // Utility class
  }

  public static IllegalArgumentException notAccepted(String option) {
    return new IllegalArgumentException(String.format(VALUE_NOT_ACCEPTED, option));
  }

  public static Map<String, Object> toObject(Object value, String option) {
    if (!(value instanceof Map<?, ?> map)) {
      throw notAccepted(option);
    }
    Map<String, Object> object = new LinkedHashMap<>();
    map.forEach((key, item) -> object.put(String.valueOf(key), item));
    return object;
  }

  public static boolean toBoolean(Object value, String option) {
    if (value instanceof Boolean bool) {
      return bool;
    }
    throw notAccepted(option);
  }

  public static int toInt(Object value, String option, int min, int max) {
    if (value instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue())
        && number.doubleValue() >= min && number.doubleValue() <= max) {
      return number.intValue();
    }
    throw notAccepted(option);
  }

  public static String toValue(Object value, String option, Collection<String> values) {
    if (value instanceof String text && values.contains(text)) {
      return text;
    }
    throw notAccepted(option);
  }

  /**
   * @return the positive ids of the list, in their order
   */
  public static List<Long> toIds(Object value, String option, int maxSize) {
    return toDistinctList(value, option, maxSize, item -> {
      if (item instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue()) && number.longValue() > 0) {
        return number.longValue();
      }
      throw notAccepted(option);
    });
  }

  public static String toText(Object value, String option) {
    if (value instanceof String text) {
      return text;
    }
    throw notAccepted(option);
  }

  /**
   * @return the texts of the list, in their order, none repeated
   */
  public static List<String> toTexts(Object value, String option, int maxSize) {
    return toDistinctList(value, option, maxSize, item -> toText(item, option));
  }

  /**
   * @return the text per language tag, an empty text removing the translation
   *         of its language; which languages and lengths are accepted is the
   *         application's own check
   */
  public static Map<String, String> toTranslations(Object value, String option) {
    Map<String, String> translations = new LinkedHashMap<>();
    toObject(value, option).forEach((language, text) -> {
      if (StringUtils.isNotBlank(toText(text, option))) {
        translations.put(language, (String) text);
      }
    });
    return translations;
  }

  /**
   * @param refused the refusal of an application's own check, naming its
   *          setting as social's model does: {@code desktop.avatarSize}
   * @return the same refusal, naming the option as the tools do:
   *         {@code desktop.avatar_size}
   */
  public static IllegalArgumentException notAccepted(IllegalArgumentException refused) {
    String setting = StringUtils.defaultString(refused.getMessage());
    return notAccepted(setting.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase());
  }

  public static Map<String, Object> objectSchema(Map<String, Object> properties, String description) {
    Map<String, Object> schema = schema("object", description);
    schema.put("properties", properties);
    schema.put("additionalProperties", false);
    return schema;
  }

  public static Map<String, Object> booleanSchema(String description) {
    return schema("boolean", description);
  }

  public static Map<String, Object> integerSchema(int min, int max, String description) {
    Map<String, Object> schema = schema("integer", description);
    schema.put("minimum", min);
    schema.put("maximum", max);
    return schema;
  }

  public static Map<String, Object> enumSchema(Collection<String> values, String description) {
    Map<String, Object> schema = schema("string", description);
    schema.put("enum", List.copyOf(values));
    return schema;
  }

  public static Map<String, Object> listSchema(String itemType, int maxSize, String description) {
    Map<String, Object> schema = schema("array", description);
    schema.put("items", schema(itemType, null));
    schema.put("maxItems", maxSize);
    schema.put("uniqueItems", true);
    return schema;
  }

  public static Map<String, Object> translationsSchema(int maxLength, String description) {
    Map<String, Object> text = schema("string", null);
    text.put("maxLength", maxLength);
    Map<String, Object> schema = schema("object", description);
    schema.put("additionalProperties", text);
    return schema;
  }

  private static <T> List<T> toDistinctList(Object value, String option, int maxSize, Function<Object, T> mapper) {
    if (!(value instanceof List<?> list) || list.size() > maxSize) {
      throw notAccepted(option);
    }
    List<T> items = list.stream().<T> map(mapper).distinct().toList();
    if (items.size() != list.size()) {
      throw notAccepted(option);
    }
    return items;
  }

  private static Map<String, Object> schema(String type, String description) {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", type);
    if (description != null) {
      schema.put("description", description);
    }
    return schema;
  }

}
