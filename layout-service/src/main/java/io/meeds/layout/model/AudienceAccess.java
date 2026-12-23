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
package io.meeds.layout.model;

/**
 * For whom a page's content is shown: either every user recipient the page
 * is built for, an item listed only when all of them can open it; or an
 * editor, whose own access decides each item, for a page sent to no user in
 * particular.
 *
 * @param editor           the editor whose access decides, null for every
 *                           user recipient
 * @param recipientsAccess for every user recipient: whether all of them are
 *                           members of a space; null for an editor
 */
public record AudienceAccess(String editor, RecipientsAccess recipientsAccess) {

  /**
   * @param  recipientsAccess whether every user recipient is a member of a
   *                            space
   * @return                  an access listing only what every user recipient
   *                          can open
   */
  public static AudienceAccess everyUserRecipient(RecipientsAccess recipientsAccess) {
    return new AudienceAccess(null, recipientsAccess);
  }

  /**
   * @param  username the editor
   * @return          an access the editor's own rights decide
   */
  public static AudienceAccess editor(String username) {
    return new AudienceAccess(username, null);
  }

  /**
   * @return whether only what every user recipient can open is shown
   */
  public boolean isEveryUserRecipient() {
    return recipientsAccess != null;
  }

}
