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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.ModelStyle;

public class LayoutStyleValidatorTest {

  @Test
  public void shouldAcceptSectionOptions() {
    for (String position : List.of("TOP_RIGHT", "BOTTOM_LEFT", "BOTH")) {
      LayoutStyleValidator.validate(page(section(style -> {
        style.setMobileOrder("REVERSED");
        style.setAnchor("controlled-AI-2");
        style.setTopbarStyle("BRAND");
        style.setDecoration("STAINS");
        style.setDecorationColor("#E4EDF8FF");
        style.setDecorationPosition(position);
      }), section(style -> style.setAnchor("other"))));
    }
  }

  @Test
  public void shouldRefuseUnknownSectionOptions() {
    assertRefused(style -> style.setMobileOrder("reversed"));
    assertRefused(style -> style.setTopbarStyle("DARK\" onclick=\"x"));
    assertRefused(style -> style.setDecoration("SQUARES"));
    assertRefused(style -> style.setDecorationPosition("CENTER"));
    assertRefused(style -> style.setDecorationColor("red;}"));
    assertRefused(style -> style.setDecorationColor("#12345"));
    assertRefused(style -> style.setDecorationColor("#1234567"));
  }

  @Test
  public void shouldRefuseInvalidAnchor() {
    for (String anchor : List.of("my anchor", "#anchor", "a\"b", "été", "cookie-settings", "Cookie-Settings", "a".repeat(65))) {
      assertEquals(LayoutStyleValidator.INVALID_ANCHOR, assertRefused(style -> style.setAnchor(anchor)));
    }
  }

  @Test
  public void shouldRefuseAnchorUsedTwiceOnThePage() {
    Container nested = page(section(style -> style.setAnchor("PRICING")));
    Container page = page(section(style -> style.setAnchor("pricing")), nested);
    assertEquals(LayoutStyleValidator.INVALID_ANCHOR_USED,
                 assertThrows(IllegalArgumentException.class, () -> LayoutStyleValidator.validate(page)).getMessage());
    // Two pages may use the same anchor
    LayoutStyleValidator.validate(nested);
    LayoutStyleValidator.validate(nested);
  }

  private String assertRefused(Consumer<ModelStyle> option) {
    Container page = page(section(option));
    return assertThrows(IllegalArgumentException.class, () -> LayoutStyleValidator.validate(page)).getMessage();
  }

  private Container page(ModelObject... sections) {
    Container container = new Container();
    container.setChildren(new ArrayList<>(List.of(sections)));
    return container;
  }

  private Container section(Consumer<ModelStyle> option) {
    ModelStyle style = new ModelStyle();
    option.accept(style);
    Container container = new Container();
    container.setCssStyle(style);
    return container;
  }

}
