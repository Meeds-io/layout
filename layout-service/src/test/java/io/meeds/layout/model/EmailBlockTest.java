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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.meeds.layout.constant.EmailNoNewContent;

/**
 * A block says that its period lists nothing only when its renderer says so:
 * the newsletter module skips a scheduled campaign on that answer, so no block
 * built another way may carry it.
 */
class EmailBlockTest {

  @Test
  void aBlockOfAPeriodThatListsNothingShowsNothingAndSaysWhy() {
    EmailBlock block = EmailBlock.noNewContent(EmailNoNewContent.NOTHING_OPEN);

    assertEquals(EmailNoNewContent.NOTHING_OPEN, block.noNewContent());
    assertNull(block.html());
    assertNull(block.text());
    assertTrue(block.items().isEmpty());
    assertTrue(block.pictures().isEmpty());
    assertTrue(block.listed().isEmpty());
  }

  @Test
  void aBlockBuiltWithoutAReasonCarriesNone() {
    List<EmailListedItem> listed = List.of(new EmailListedItem("activity", "5", true, 0));

    assertNull(new EmailBlock("<p>a</p>", null, List.of()).noNewContent());
    assertNull(new EmailBlock("<p>a</p>", null, List.of("a"), List.of()).noNewContent());
    EmailBlock listing = new EmailBlock("<p>a</p>", null, List.of("a"), List.of(), listed);
    assertNull(listing.noNewContent());
    assertEquals(listed, listing.listed());
  }

}
