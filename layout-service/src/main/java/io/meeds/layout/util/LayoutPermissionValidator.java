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

import java.util.Arrays;

import org.apache.commons.lang3.StringUtils;

import org.exoplatform.portal.config.UserACL;

/**
 * Validates the edit permission a page or a site is given: a new value is
 * checked, an unchanged one is accepted. A refused value fails the save with an
 * {@link IllegalArgumentException}.
 */
public final class LayoutPermissionValidator {

  /** The refusal of a new edit permission. */
  public static final String INVALID_EDIT_PERMISSION = "layout.permissions.invalidEditPermission";

  private LayoutPermissionValidator() {
    // Static utility
  }

  /**
   * Validates a given edit permission of type groupId or
   * membershipType:groupId
   *
   * @param editPermission the given value, null when none is given
   * @param storedEditPermission the stored value, null when there is none: an
   *          unchanged value is accepted, in either form
   * @param guestsGroup the platform's guests group
   * @throws IllegalArgumentException when a new value is refused
   */
  public static void validateEditPermission(String editPermission, String storedEditPermission, String guestsGroup) {
    if (editPermission == null) {
      return;
    }
    String[] membership = parsePermission(editPermission);
    if (storedEditPermission != null && Arrays.equals(membership, parsePermission(storedEditPermission))) {
      return;
    }
    if (UserACL.EVERYONE.equals(membership[1]) || StringUtils.equals(guestsGroup, membership[1])) {
      throw new IllegalArgumentException(INVALID_EDIT_PERMISSION);
    }
  }

  /**
   * The membership type, {@code *} when the value has none, then the group
   */
  private static String[] parsePermission(String permission) {
    String[] parts = permission.split(":");
    return parts.length == 2 ? new String[] { parts[0].trim(), parts[1].trim() } : new String[] { "*", permission };
  }

}
