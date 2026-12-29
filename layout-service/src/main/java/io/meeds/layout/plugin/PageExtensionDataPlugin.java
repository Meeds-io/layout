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
package io.meeds.layout.plugin;

import org.exoplatform.portal.mop.page.PageKey;

/**
 * Lets an add-on keep the data it holds about a page, outside of the page's
 * layout, when the page is saved as a template or exported, then when a page is
 * made from it
 */
public interface PageExtensionDataPlugin {

  /**
   * @return the name the data is stored under in the template, unique among the
   *         plugins
   */
  String getName();

  /**
   * @param  pageKey the page saved as a template or exported
   * @return         the data to keep, null or blank when there is none
   */
  String exportData(PageKey pageKey);

  /**
   * Writes the exported data on a page made from it, in place of the data the
   * page holds. The plugin checks what the user may write.
   *
   * @param pageKey  the page made from the template or the archive
   * @param data     what {@link #exportData(PageKey)} returned, null when there
   *                 was none: the page is left without data
   * @param username the user who makes the page
   */
  void importData(PageKey pageKey, String data, String username);

}
