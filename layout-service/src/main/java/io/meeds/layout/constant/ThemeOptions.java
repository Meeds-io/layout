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
package io.meeds.layout.constant;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The option names each drawer of the Theme Edition writes: the theme
 * variables of the platform's branding configuration and the page settings
 * of a theme, grouped as the page groups them. A variable the configuration
 * declares but no drawer writes is not an option: the Topbar drawer offers no
 * gradient, so the topbar has no background image option. A background image
 * option takes none or one gradient: the image file itself is uploaded in the
 * drawer. The Tertiary color is no longer a theme option.
 */
public final class ThemeOptions {

  public static final String      BACKGROUND_IMAGE_SUFFIX    = "BackgroundImage";

  public static final String      PAGE_WIDTH                 = "pageWidth";

  public static final String      PAGE_BACKGROUND_COLOR      = "pageBackgroundColor";

  public static final String      PAGE_BACKGROUND_IMAGE      = "pageBackgroundImage";

  public static final String      PAGE_BACKGROUND_SIZE       = "pageBackgroundSize";

  public static final String      PAGE_BACKGROUND_REPEAT     = "pageBackgroundRepeat";

  public static final String      PAGE_BACKGROUND_POSITION   = "pageBackgroundPosition";

  public static final String      PAGE_BACKGROUND_ATTACHMENT = "pageBackgroundAttachment";

  public static final Set<String> COLORS                     = Set.of("primaryColor", "secondaryColor");

  public static final Set<String> FONT                       = Set.of("fontFamily");

  public static final Set<String> TOPBAR                     = union(suffixed("topBar",
                                                                              "BackgroundColor",
                                                                              "BackgroundPosition",
                                                                              "BackgroundSize",
                                                                              "BackgroundRepeat"),
                                                                     text("topBarText"),
                                                                     Set.of("topBarIconColor",
                                                                            "topBarSticky",
                                                                            "topBarBackgroundScrollColor"));

  public static final Set<String> SIDEBARS                   = union(background("sideBar"),
                                                                     text("sideBarText"),
                                                                     text("sideBarTextSubtitle"),
                                                                     Set.of("sideBarIconColor"));

  public static final Set<String> DRAWERS                    = union(background("drawer"),
                                                                     text("drawerText"),
                                                                     text("drawerTextSubtitle"),
                                                                     text("drawerTextTitle"),
                                                                     text("drawerTextHeader"),
                                                                     Set.of("drawerIconColor"));

  public static final Set<String> PAGE_OPTIONS               = Set.of(PAGE_WIDTH,
                                                                      PAGE_BACKGROUND_COLOR,
                                                                      PAGE_BACKGROUND_IMAGE,
                                                                      PAGE_BACKGROUND_SIZE,
                                                                      PAGE_BACKGROUND_REPEAT,
                                                                      PAGE_BACKGROUND_POSITION,
                                                                      PAGE_BACKGROUND_ATTACHMENT);

  public static final Set<String> PAGE_AND_APPS              = union(PAGE_OPTIONS,
                                                                     sides("pageMargin"),
                                                                     sides("appMargin"),
                                                                     Set.of("appBorderColor", "appBorderSize", "appBoxShadow", "borderRadius"),
                                                                     corners("appBorderRadius"),
                                                                     background("app"),
                                                                     text("appText"),
                                                                     text("appTextTitle"),
                                                                     text("appTextHeader"),
                                                                     text("appTextSubtitle"),
                                                                     Set.of("appIconColor"),
                                                                     textBackground("appTextTitleBackground"),
                                                                     textBackground("appTextHeaderBackground"));

  private ThemeOptions() {
  }

  private static Set<String> background(String prefix) {
    return suffixed(prefix, "BackgroundColor", BACKGROUND_IMAGE_SUFFIX, "BackgroundPosition", "BackgroundSize", "BackgroundRepeat");
  }

  private static Set<String> text(String prefix) {
    return suffixed(prefix, "Color", "FontSize", "FontStyle", "FontWeight");
  }

  private static Set<String> sides(String prefix) {
    return suffixed(prefix, "Top", "Right", "Bottom", "Left");
  }

  private static Set<String> corners(String prefix) {
    return suffixed(prefix, "TopLeft", "TopRight", "BottomLeft", "BottomRight");
  }

  private static Set<String> textBackground(String prefix) {
    return suffixed(prefix,
                    "Color",
                    "Image",
                    "Position",
                    "Size",
                    "Repeat",
                    "PaddingTop",
                    "PaddingRight",
                    "PaddingBottom",
                    "PaddingLeft",
                    "Radius");
  }

  private static Set<String> suffixed(String prefix, String... suffixes) {
    return unmodifiable(Arrays.stream(suffixes).map(prefix::concat));
  }

  @SafeVarargs
  private static Set<String> union(Set<String>... sets) {
    return unmodifiable(Stream.of(sets).flatMap(Set::stream));
  }

  private static Set<String> unmodifiable(Stream<String> names) {
    Set<String> ordered = names.collect(Collectors.toCollection(LinkedHashSet::new));
    return Collections.unmodifiableSet(ordered);
  }
}
