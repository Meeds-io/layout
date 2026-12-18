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
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * An area of a theme, one per drawer of the Theme Edition: each area accepts
 * exactly the options its drawer writes, the theme variables as named in the
 * platform's branding configuration and the page settings of the theme.
 */
public enum ThemePart {
  @JsonProperty("colors")
  COLORS("colors", ThemeOptions.COLORS),
  @JsonProperty("font")
  FONT("font", ThemeOptions.FONT),
  @JsonProperty("topbar")
  TOPBAR("topbar", ThemeOptions.TOPBAR),
  @JsonProperty("sidebars")
  SIDEBARS("sidebars", ThemeOptions.SIDEBARS),
  @JsonProperty("drawers")
  DRAWERS("drawers", ThemeOptions.DRAWERS),
  @JsonProperty("page_and_apps")
  PAGE_AND_APPS("page_and_apps", ThemeOptions.PAGE_AND_APPS);

  public static final String PART_NOT_ACCEPTED = "value is not accepted for part";

  private final String       value;

  private final Set<String>  themeOptions;

  ThemePart(String partValue, Set<String> partOptions) {
    this.value = partValue;
    this.themeOptions = partOptions;
  }

  /**
   * @param  partValue the value an agent sent
   * @return           the matching part
   * @throws IllegalArgumentException with the tool's fixed message when the
   *                                    value is omitted or outside the
   *                                    vocabulary
   */
  public static ThemePart parse(String partValue) {
    if (StringUtils.isBlank(partValue)) {
      throw new IllegalArgumentException(PART_NOT_ACCEPTED);
    }
    return Arrays.stream(values())
                 .filter(p -> p.value.equalsIgnoreCase(partValue.trim()))
                 .findFirst()
                 .orElseThrow(() -> new IllegalArgumentException(PART_NOT_ACCEPTED));
  }

  public String getValue() {
    return value;
  }

  /**
   * @return the theme variables the part's drawer writes
   */
  public Set<String> getThemeOptions() {
    return themeOptions;
  }
}
