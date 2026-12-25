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
 * A content a block lists, with who may open it when the block is rendered
 *
 * @param objectType the content's type
 * @param objectId   its id
 * @param allUsers   whether every user of the platform may open it
 * @param spaceId    the space whose members alone may open it, 0 when all users
 *                     may or when no user may
 */
public record EmailListedItem(String objectType, String objectId, boolean allUsers, long spaceId) {

  public static EmailListedItem ofAllUsers(String objectType, String objectId) {
    return new EmailListedItem(objectType, objectId, true, 0);
  }

  public static EmailListedItem ofSpace(String objectType, String objectId, long spaceId) {
    return new EmailListedItem(objectType, objectId, false, spaceId);
  }

  public static EmailListedItem ofNoUser(String objectType, String objectId) {
    return new EmailListedItem(objectType, objectId, false, 0);
  }

}
