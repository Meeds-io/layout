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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package io.meeds.layout.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import io.meeds.layout.model.LayoutModel;

class DatabindUtilsTest {

  @Test
  void hasBackgroundImageIsFalseWithNoImage() {
    LayoutModel section = new LayoutModel();
    section.setBackgroundColor("#FFFFFF");
    section.setChildren(List.of(new LayoutModel()));

    assertFalse(DatabindUtils.hasBackgroundImage(null));
    assertFalse(DatabindUtils.hasBackgroundImage(section));
  }

  @Test
  void hasBackgroundImageReadsEachImageOfTheSection() {
    assertHasBackgroundImage(LayoutModel::setBackgroundImage);
    assertHasBackgroundImage(LayoutModel::setAppBackgroundImage);
    assertHasBackgroundImage(LayoutModel::setTextTitleBackgroundImage);
    assertHasBackgroundImage(LayoutModel::setTextHeaderBackgroundImage);
    assertHasBackgroundImage(LayoutModel::setTextBackgroundImage);
    assertHasBackgroundImage(LayoutModel::setTextSubtitleBackgroundImage);
  }

  @Test
  void hasBackgroundImageReadsTheElementsTheSectionHolds() {
    LayoutModel application = new LayoutModel();
    application.setBackgroundImage("aW1hZ2U=");
    LayoutModel cell = new LayoutModel();
    cell.setChildren(List.of(application));
    LayoutModel section = new LayoutModel();
    section.setChildren(List.of(new LayoutModel(), cell));

    assertTrue(DatabindUtils.hasBackgroundImage(section));
  }

  private void assertHasBackgroundImage(BiConsumer<LayoutModel, String> setter) {
    LayoutModel section = new LayoutModel();
    setter.accept(section, "aW1hZ2U=");
    assertTrue(DatabindUtils.hasBackgroundImage(section));
  }

}
