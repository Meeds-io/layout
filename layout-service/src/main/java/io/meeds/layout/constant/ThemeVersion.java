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
package io.meeds.layout.constant;

import java.util.Arrays;

import org.apache.commons.lang3.StringUtils;

/**
 * The version of a theme a change applies to: the light one, the dark one,
 * or both with the same value; for the app background, border, title and
 * header background colours and a gradient background image, both sets the
 * light version, and the dark one resolves as if only the light one were set,
 * unless it stores the option or the theme's own configuration sets a dark
 * value for it, where it takes the value sent. The settings both versions share (font, text
 * sizes, layout) are written once, whatever the version.
 */
public enum ThemeVersion {
  LIGHT("light"), DARK("dark"), BOTH("both");

  public static final String VERSION_NOT_ACCEPTED = "value is not accepted for version";

  private final String       value;

  ThemeVersion(String versionValue) {
    this.value = versionValue;
  }

  /**
   * @param  versionValue the value an agent sent, null for the light version
   * @return              the matching version
   * @throws IllegalArgumentException with the tool's fixed message when the
   *                                    value is outside the vocabulary
   */
  public static ThemeVersion parse(String versionValue) {
    if (versionValue == null) {
      return LIGHT;
    }
    return Arrays.stream(values())
                 .filter(v -> v.value.equalsIgnoreCase(StringUtils.trim(versionValue)))
                 .findFirst()
                 .orElseThrow(() -> new IllegalArgumentException(VERSION_NOT_ACCEPTED));
  }

  public String getValue() {
    return value;
  }

  public boolean isLight() {
    return this != DARK;
  }

  public boolean isDark() {
    return this != LIGHT;
  }
}
