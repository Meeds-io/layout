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

import java.util.List;

/**
 * What an application shows in a newsletter's email
 *
 * @param html     the block's HTML, its content links left as they are stored:
 *                   the newsletter module resolves them
 * @param text     the block's plain text; the newsletter module makes its own
 *                   from the HTML when the block holds a content link
 * @param items    the titles of the contents the block lists, in their order,
 *                   none for a block that lists none
 * @param pictures the platform's pictures the HTML shows
 * @param listed   the contents the block lists with who may open each, one
 *                   that has no title included, none for a block that lists none
 */
public record EmailBlock(String html, String text, List<String> items, List<EmailPicture> pictures, List<EmailListedItem> listed) {

  public EmailBlock {
    items = items == null ? List.of() : List.copyOf(items);
    pictures = pictures == null ? List.of() : List.copyOf(pictures);
    listed = listed == null ? List.of() : List.copyOf(listed);
  }

  public EmailBlock(String html, String text, List<String> items, List<EmailPicture> pictures) {
    this(html, text, items, pictures, null);
  }

  public EmailBlock(String html, String text, List<EmailPicture> pictures) {
    this(html, text, null, pictures);
  }

}
