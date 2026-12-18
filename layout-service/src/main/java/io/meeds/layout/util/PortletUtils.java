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

import org.apache.commons.lang3.StringUtils;

public class PortletUtils {

  private PortletUtils() {
    // Utility class
  }

  /**
   * @param contentId a window's content id, or a portlet name
   * @return the portlet name a window's content id names: the segment of the
   *         content id after its last "/", the whole id when it has none,
   *         null when it is blank
   */
  public static String getPortletName(String contentId) {
    if (StringUtils.isBlank(contentId)) {
      return null;
    }
    return contentId.contains("/") ? StringUtils.substringAfterLast(contentId, "/") : contentId;
  }

}
