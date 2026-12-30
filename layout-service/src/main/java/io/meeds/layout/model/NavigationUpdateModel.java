/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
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

import java.util.Map;

import lombok.Data;

@Data
public class NavigationUpdateModel {

  private String              nodeLabel;

  private String              pageRef;

  private String              target;

  private boolean             visible;

  private boolean             scheduled;

  private Long                startScheduleDate;

  private Long                endScheduleDate;

  private String              icon;

  /**
   * The page name per language tag, merged over the stored ones, a blank text
   * removing that language's; null leaves the stored names and the node's
   * label as they are, whatever nodeLabel says
   */
  private Map<String, String> labels;

  /** The icon's color, a CSS hex color; blank removes it, null keeps the stored one */
  private String              iconColor;

  /**
   * The page's description per language tag, merged over the stored ones, a
   * blank text removing that language's; null keeps the stored ones
   */
  private Map<String, String> descriptions;

}
