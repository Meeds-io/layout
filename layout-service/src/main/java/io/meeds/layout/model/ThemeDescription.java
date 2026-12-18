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
package io.meeds.layout.model;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A theme as an administrator sees it in the Theme Edition, by area: the
 * settings both versions share once, then the light and the dark version,
 * each value the effective one. A text or icon color nothing sets is Auto,
 * calculated from its background. A dark value nothing sets is Automatic,
 * calculated from the light one, for the brand colors, a background or
 * border of a hex light color and a gradient holding one; any other dark
 * value nothing sets is the light one.
 *
 * @param id the theme id
 * @param name the theme name
 * @param defaultTheme whether it is the Default Theme, which cannot be
 *          renamed nor deleted
 * @param inUse whether it is the theme in use
 * @param custom whether an administrator added it
 * @param shared area to option to value, for the settings both versions
 *          share
 * @param light area to option to value, for the light version
 * @param dark area to option to value, for the dark version
 * @param lightAuto the light text and icon colors that are Auto
 * @param darkAuto the dark text and icon colors that are Auto
 * @param darkAutomatic the other dark values that are Automatic
 */
public record ThemeDescription(@JsonProperty("id") long id,
                               @JsonProperty("name") String name,
                               @JsonProperty("default_theme") boolean defaultTheme,
                               @JsonProperty("in_use") boolean inUse,
                               @JsonProperty("custom") boolean custom,
                               @JsonProperty("shared") Map<String, Map<String, String>> shared,
                               @JsonProperty("light") Map<String, Map<String, String>> light,
                               @JsonProperty("dark") Map<String, Map<String, String>> dark,
                               @JsonProperty("light_auto") List<String> lightAuto,
                               @JsonProperty("dark_auto") List<String> darkAuto,
                               @JsonProperty("dark_automatic") List<String> darkAutomatic) {
}
