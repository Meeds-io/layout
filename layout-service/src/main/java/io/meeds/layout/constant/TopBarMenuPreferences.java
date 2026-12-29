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

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The display options of the top bar navigation application (social's
 * TopBarMenu portlet), stored as preferences of its window in a site layout:
 * the preference names and the values each one accepts. A window with none
 * of them stored displays the menu as it was before the options existed.
 */
public final class TopBarMenuPreferences {

  public static final String              PORTLET_NAME                  = "TopBarMenu";

  public static final String              SELECTED_ITEM_STYLE           = "selectedItemStyle";

  public static final String              SELECTED_ITEM_COLOR           = "selectedItemColor";

  public static final String              SUBMENUS                      = "submenus";

  /**
   * The number of columns of the submenus' groups when submenus are shown in
   * columns, a JSON object: page name in the top bar, then group name in its
   * submenu, then 1 or 2. A group it does not name has one column.
   */
  public static final String              SUBMENU_COLUMNS               = "submenuColumns";

  /**
   * The card shown at the end of a submenu shown in columns, a JSON object:
   * page name in the top bar, then the card's fields, {@link #CARD_FIELDS}
   */
  public static final String              SUBMENU_CARDS                 = "submenuCards";

  /**
   * The name that tells the menus of one site apart, under which the images
   * of its cards are stored. The settings' save generates it, and it is not
   * one of {@link #NAMES}; a site's layout may still carry one of any form.
   */
  public static final String              MENU_NAME                     = "menuName";

  /** Whether the card is shown, true or false */
  public static final String              CARD_SHOW                     = "show";

  /** Whether the card's link opens in the same tab, true or false */
  public static final String              CARD_SAME_TAB                 = "sameTab";

  /** The address the card's link opens */
  public static final String              CARD_URL                      = "url";

  /** The card's background, a CSS hex color */
  public static final String              CARD_COLOR                    = "color";

  /** The card's texts, each one an object: language, then text */
  public static final List<String>        CARD_TEXTS                    = List.of("label", "title", "text", "linkLabel");

  /** Every field of a card, in the drawer's order */
  public static final List<String>        CARD_FIELDS                   = List.of(CARD_SHOW,
                                                                                  "label",
                                                                                  "title",
                                                                                  "text",
                                                                                  "linkLabel",
                                                                                  CARD_URL,
                                                                                  CARD_SAME_TAB,
                                                                                  CARD_COLOR);

  public static final String              OPEN_SUBMENUS_ON              = "openSubmenusOn";

  public static final String              SHOW_ICONS_IN_TOP_BAR         = "showIconsInTopBar";

  public static final String              SHOW_ICONS_IN_SUBMENUS        = "showIconsInSubmenus";

  public static final String              SHOW_DESCRIPTIONS_IN_SUBMENUS = "showDescriptionsInSubmenus";

  public static final String              ON_SCROLL                     = "onScroll";

  public static final String              AT_TOP                        = "atTop";

  public static final String              MOBILE                        = "mobile";

  /** A CSS hex color of 3, 4, 6 or 8 digits */
  public static final Pattern             COLOR_PATTERN                 =
                                                        Pattern.compile("^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");

  /** The values each enumerated preference accepts, in the drawer's order */
  public static final Map<String, List<String>> ENUMERATED_VALUES           =
                                                                    Map.of(SELECTED_ITEM_STYLE,
                                                                           List.of("LINE", "BACKGROUND", "TEXT"),
                                                                           SUBMENUS,
                                                                           List.of("LIST", "COLUMNS"),
                                                                           OPEN_SUBMENUS_ON,
                                                                           List.of("HOVER", "CLICK"),
                                                                           ON_SCROLL,
                                                                           List.of("SCROLLS_AWAY", "STAYS_AT_TOP", "FLOATS"),
                                                                           AT_TOP,
                                                                           List.of("SOLID", "TRANSPARENT"),
                                                                           MOBILE,
                                                                           List.of("MENU_BUTTON", "SCROLLING_TABS"));

  public static final List<String>        BOOLEAN_PREFERENCES           = List.of(SHOW_ICONS_IN_TOP_BAR,
                                                                                  SHOW_ICONS_IN_SUBMENUS,
                                                                                  SHOW_DESCRIPTIONS_IN_SUBMENUS);

  public static final List<String>        COLOR_PREFERENCES             = List.of(SELECTED_ITEM_COLOR);

  /** Every preference name, in the drawer's order */
  public static final List<String>        NAMES                         = Arrays.asList(SELECTED_ITEM_STYLE,
                                                                                        SELECTED_ITEM_COLOR,
                                                                                        SUBMENUS,
                                                                                        SUBMENU_COLUMNS,
                                                                                        SUBMENU_CARDS,
                                                                                        OPEN_SUBMENUS_ON,
                                                                                        SHOW_ICONS_IN_TOP_BAR,
                                                                                        SHOW_ICONS_IN_SUBMENUS,
                                                                                        SHOW_DESCRIPTIONS_IN_SUBMENUS,
                                                                                        ON_SCROLL,
                                                                                        AT_TOP,
                                                                                        MOBILE);

  private TopBarMenuPreferences() {
    // Constants class
  }

}
