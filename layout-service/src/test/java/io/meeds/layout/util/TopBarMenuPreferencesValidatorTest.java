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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class TopBarMenuPreferencesValidatorTest {

  @Test
  public void acceptsEveryOptionTheDrawerSends() {
    Map<String, String> preferences = new HashMap<>();
    preferences.put("selectedItemStyle", "BACKGROUND");
    preferences.put("selectedItemColor", "#1A2b3C");
    preferences.put("submenus", "COLUMNS");
    preferences.put("submenuColumns", "{\"product\":{\"overview\":2,\"technology\":1},\"community\":{}}");
    preferences.put("openSubmenusOn", "CLICK");
    preferences.put("showIconsInTopBar", "true");
    preferences.put("showIconsInSubmenus", "false");
    preferences.put("showDescriptionsInSubmenus", "true");
    preferences.put("onScroll", "FLOATS");
    preferences.put("atTop", "TRANSPARENT");
    preferences.put("mobile", "MENU_BUTTON");
    assertDoesNotThrow(() -> TopBarMenuPreferencesValidator.validate(preferences));
    assertNull(TopBarMenuPreferencesValidator.findRefused(preferences));
  }

  @Test
  public void acceptsANullValueAsARemoval() {
    Map<String, String> preferences = new HashMap<>();
    preferences.put("onScroll", null);
    preferences.put("selectedItemColor", null);
    assertDoesNotThrow(() -> TopBarMenuPreferencesValidator.validate(preferences));
  }

  @Test
  public void refusesAPreferenceThatIsNotADisplayOption() {
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> TopBarMenuPreferencesValidator.validate(Map.of("mcp.settingsOwner",
                                                                                                         "5")));
    assertEquals(TopBarMenuPreferencesValidator.UNKNOWN_PREFERENCE, refusal.getMessage());
    assertEquals("cardUrl", TopBarMenuPreferencesValidator.findRefused(Map.of("cardUrl", "https://meeds.io")));
    // The menu is aligned by the site layout's own options
    assertEquals("alignment", TopBarMenuPreferencesValidator.findRefused(Map.of("alignment", "LEFT")));
  }

  @Test
  public void refusesNoPreferences() {
    assertThrows(IllegalArgumentException.class, () -> TopBarMenuPreferencesValidator.validate(null));
  }

  @ParameterizedTest
  @ValueSource(strings = { "selectedItemStyle=UNDERLINE", "selectedItemStyle=line", "submenus=GRID", "openSubmenusOn=FOCUS",
      "onScroll=STICKY", "atTop=", "mobile=DRAWER", "showIconsInTopBar=yes", "showIconsInSubmenus=TRUE",
      "showDescriptionsInSubmenus=1" })
  public void refusesAValueOutsideTheOptionsList(String preference) {
    String name = preference.substring(0, preference.indexOf('='));
    String value = preference.substring(preference.indexOf('=') + 1);
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> TopBarMenuPreferencesValidator.validate(Map.of(name, value)));
    assertEquals(TopBarMenuPreferencesValidator.INVALID_VALUE, refusal.getMessage());
    assertEquals(name, TopBarMenuPreferencesValidator.findRefused(Map.of(name, value)));
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "product", "2", "null", "[]", "[{\"product\":{\"overview\":2}}]", "{\"product\":2}",
      "{\"product\":[2]}", "{\"product\":null}", "{\"product\":{\"overview\":3}}", "{\"product\":{\"overview\":0}}",
      "{\"product\":{\"overview\":\"2\"}}", "{\"product\":{\"overview\":1.5}}", "{\"product\":{\"overview\":null}}",
      "{\"product\":{\"overview\":2}", "{\"product\":{}} {}", "{\"product\":{\"overview\":1,\"overview\":2}}" })
  public void refusesAnyOtherSubmenuColumns(String columns) {
    assertEquals("submenuColumns", TopBarMenuPreferencesValidator.findRefused(Map.of("submenuColumns", columns)));
  }

  @Test
  public void refusesSubmenuColumnsLongerThanTheLimit() {
    String prefix = "{\"";
    String suffix = "\":{\"overview\":2}}";
    String longest = "p".repeat(TopBarMenuPreferencesValidator.MAX_JSON_LENGTH - prefix.length() - suffix.length());
    assertNull(TopBarMenuPreferencesValidator.findRefused(Map.of("submenuColumns", prefix + longest + suffix)));
    assertEquals("submenuColumns",
                 TopBarMenuPreferencesValidator.findRefused(Map.of("submenuColumns", prefix + longest + "p" + suffix)));
  }

  @ParameterizedTest
  @ValueSource(strings = { "#abc", "#abcd", "#aabbcc", "#aabbccdd", "#ABCDEF" })
  public void acceptsAHexColorOf3468Digits(String color) {
    assertDoesNotThrow(() -> TopBarMenuPreferencesValidator.validate(Map.of("selectedItemColor", color)));
  }

  @ParameterizedTest
  @ValueSource(strings = { "#abcde", "#abcdefa", "#ab", "abc", "red", "transparent", "#abg", "rgb(0,0,0)", "#abc;color:red",
      "javascript:alert(1)", " #abc", "#abc\n" })
  public void refusesAnyOtherColor(String color) {
    assertThrows(IllegalArgumentException.class,
                 () -> TopBarMenuPreferencesValidator.validate(Map.of("selectedItemColor", color)));
  }

}
