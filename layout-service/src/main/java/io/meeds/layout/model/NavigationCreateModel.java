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

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NavigationCreateModel {

  private Long                parentNodeId;

  private Long                previousNodeId;

  private String              nodeLabel;

  private String              nodeId;

  private boolean             visible;

  private boolean             scheduled;

  private boolean             draft;

  private Long                startScheduleDate;

  private Long                endScheduleDate;

  private String              pageRef;

  private String              target;

  private boolean             isPasteMode;

  private String              icon;

  private Map<String, String> labels;

  /** The icon's color, a CSS hex color; null or blank for none */
  private String              iconColor;

  /** The page's description per language tag; null for none */
  private Map<String, String> descriptions;

  public NavigationCreateModel(Long parentNodeId, // NOSONAR
                               Long previousNodeId,
                               String nodeLabel,
                               String nodeId,
                               boolean visible,
                               boolean scheduled,
                               boolean draft,
                               Long startScheduleDate,
                               Long endScheduleDate,
                               String pageRef,
                               String target,
                               boolean isPasteMode,
                               String icon,
                               Map<String, String> labels) {
    this(parentNodeId,
         previousNodeId,
         nodeLabel,
         nodeId,
         visible,
         scheduled,
         draft,
         startScheduleDate,
         endScheduleDate,
         pageRef,
         target,
         isPasteMode,
         icon,
         labels,
         null,
         null);
  }

}
