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
package io.meeds.layout.constant;

/**
 * Why a block that lists the contents of a period lists none in an email
 */
public enum EmailNoNewContent {

  /** Nothing the block's settings admit was published in the period */
  NOTHING_PUBLISHED,

  /** Contents were published, and the block could show none of them to the readers it is rendered for */
  NOTHING_OPEN,

  /** The contents read stopped at their bound before one was found */
  LIST_CUT

}
