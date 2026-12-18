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

import java.util.Map;

import io.meeds.portal.theme.model.ThemeSettings;

/**
 * What the Theme Edition's drawer decides a value of a theme update with.
 *
 * @param id         the theme id
 * @param stored     the theme's stored settings
 * @param edited     the settings the update writes, a value left out removed
 *                     once decided
 * @param configured the theme's configured settings
 * @param defaults   the platform's default values
 * @param username   the user who updates the theme
 */
public record ThemeDrawerInputs(long id,
                                ThemeSettings stored,
                                ThemeSettings edited,
                                ThemeSettings configured,
                                Map<String, String> defaults,
                                String username) {
}
